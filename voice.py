"""Talk to Pico with push-to-talk, or process a recorded WAV file offline."""

import argparse
import re
import threading
import wave
from contextlib import ExitStack
from itertools import chain
from pathlib import Path
from tempfile import NamedTemporaryFile

from pico_runtime import load_brain, load_needle


SAMPLE_RATE = 16_000
MAX_RECORDING_SECONDS = 30
MIN_WORD_CONFIDENCE = 0.55
TIMER_HINTS = ["timer", "seconds", "minutes", "hours"]
NON_COMMAND = re.compile(
    r"\b(?:not|dont|cancel|stop|pause|delete|without|instead|except)\b"
    r"|^(?:what|how|why|when|where|is|was|did|does)\b", re.I
)


def choose_mic(sounddevice, current):
    devices = sounddevice.query_devices()
    inputs = {i: d["name"] for i, d in enumerate(devices) if d["max_input_channels"]}
    for index, name in inputs.items():
        device = devices[index]
        host = sounddevice.query_hostapis(device["hostapi"])["name"]
        print(f"  {index}  {name} ({host}, {int(device['default_samplerate'])} Hz)")
    choice = input("Mic number (Enter keeps current mic): ").strip()
    if choice.isdecimal() and int(choice) in inputs:
        return int(choice)
    return current


def record_turn(sounddevice, device=None):
    """Read mono PCM until Enter is pressed, and give Whistle 16 kHz samples."""
    import numpy as np

    rate = int(sounddevice.query_devices(device, kind="input")["default_samplerate"])

    pcm = bytearray()
    limit = rate * MAX_RECORDING_SECONDS * 2
    complete = True

    def collect(samples, _frames, _time, status):
        nonlocal complete
        if status.input_overflow or len(pcm) + len(samples) > limit:
            complete = False
            raise sounddevice.CallbackStop
        pcm.extend(samples)

    with sounddevice.RawInputStream(device=device, samplerate=rate, channels=1, dtype="int16", callback=collect):
        input(f"Recording for up to {MAX_RECORDING_SECONDS} seconds. Press Enter to stop. ")

    if not complete:
        raise RuntimeError("The recording was cut off. Please try a shorter recording.")
    samples = np.frombuffer(pcm, dtype=np.int16).astype(np.float32) / 32768
    if rate != SAMPLE_RATE and samples.size:
        import soxr

        samples = soxr.resample(samples, rate, SAMPLE_RATE, quality="HQ")
    if samples.size:
        samples -= samples.mean()
        peak = float(np.max(np.abs(samples)))
        if peak < 0.003:
            raise RuntimeError("Mic is very quiet. Move closer or type /mic to switch microphones.")
        if peak < 0.5:
            samples *= min(8, 0.5 / peak)
    return samples


def voice_reply(synth, text, reply_path=None):
    """Write heart-nano's PCM as it is generated to the speaker or a WAV file."""
    import numpy as np

    chunks = iter(synth.synthesize_stream(text))
    first = next(chunks, None)
    if first is None:
        raise RuntimeError("The voice model did not generate any audio.")
    chunks = chain((first,), chunks)

    if reply_path is None:
        import sounddevice

        with sounddevice.RawOutputStream(samplerate=synth.sample_rate, channels=1, dtype="float32") as stream:
            for chunk in chunks:
                stream.write(chunk)
        return

    with NamedTemporaryFile(dir=reply_path.parent, suffix=".wav", delete=False) as temporary:
        staging = Path(temporary.name)
    try:
        with wave.open(str(staging), "wb") as output:
            output.setparams((1, 2, synth.sample_rate, 0, "NONE", "not compressed"))
            for chunk in chunks:
                pcm = np.rint(np.clip(chunk, -1, 1) * 32767).astype("<i2")
                output.writeframesraw(pcm.tobytes())
        staging.replace(reply_path)
    finally:
        staging.unlink(missing_ok=True)
    print(f"Audio saved to {reply_path}", flush=True)


def duration_confident(words, seconds, threshold=MIN_WORD_CONFIDENCE):
    """Check the spoken quantity and unit, ignoring unrelated words like 'a' or 'set'."""
    from main import DURATION, requested_seconds

    # Align the confidence values with the word timestamps, which can differ
    # from the final transcript in punctuation or numeric formatting.
    tokens = [entry.get("word", "") for entry in words]
    spoken = " ".join(tokens)
    if requested_seconds(spoken) != seconds:
        return False
    spans = []
    for match in DURATION.finditer(spoken):
        article = re.match(r"(?:a|an)\s+(?=[a-z])", match["amount"], re.I)
        spans.append((match.start() + (article.end() if article else 0), match.end()))
    offset = 0
    for token, entry in zip(tokens, words):
        end = offset + len(token)
        if any(offset < stop and end > start for start, stop in spans):
            if entry.get("probability", 0) < threshold:
                return False
        offset = end + 1
    return True


def confirm_duration(seconds):
    prompt = f"Start a timer for {seconds} seconds? [y/N] "
    return input(prompt).strip().casefold() in {"y", "yes"}


def retry_audio(audio):
    """Reframe short commands so long pauses and keyboard clicks matter less."""
    import numpy as np

    if isinstance(audio, Path):
        from cactus.agent.audio import _read_wav
        audio = _read_wav(audio)
    samples = np.asarray(audio, dtype=np.float32)
    frame = SAMPLE_RATE // 50
    count = len(samples) // frame
    if count < 3:
        return samples
    frames = samples[:count * frame].reshape(count, frame)
    levels = np.sqrt(np.mean(frames * frames, axis=1))
    # Keep quiet consonants around the speech. Do not clip to a single peak.
    active = np.flatnonzero(levels > max(0.001, np.percentile(levels, 95) * 0.08))
    if len(active) >= 3:
        start = max(0, (active[0] - 8) * frame)
        end = (active[-1] + 10) * frame
        samples = samples[start:end]
    return np.pad(samples, (800, 1600))


def likely_timer(brain, text):
    """LFM identifies the action. Only the transcript supplies the duration."""
    from pico_runtime import reply

    messages = [{"role": "system", "content": (
        "Extract the intended action from the transcript. Use one label only: "
        "timer, music, cancel, question, other. Recognize speech-to-text errors. "
        "If the speaker wants a countdown, choose timer."
    )}]
    for example, intent in (
        ("Start a time her of eight seconds.", "timer"),
        ("Stop the countdown.", "cancel"),
        ("Play a song for 20 seconds.", "music"),
        ("How do I set a timer?", "question"),
        ("I have three minutes.", "other"),
        ("Set uh twelve second timers.", "timer"),
    ):
        messages.append({"role": "user", "content": example})
        messages.append({"role": "assistant", "content": intent})
    messages.append({"role": "user", "content": text})
    intent = reply(brain, messages, temperature=0.0).strip().casefold()
    return intent in {"timer", "countdown"}


def process_turn(whistle, needle, brain, audio, waiting_for_duration, confirm=None):
    from main import CANONICAL_TIMER, NON_ACTION, TIMER_REQUEST, requested_seconds, respond

    if isinstance(audio, Path) or len(audio) > 0:
        result = whistle.transcribe(audio, language="en", word_timestamps=True)
    else:
        result = {}
    text = result.get("text", "").strip()
    if not text:
        return "I didn't hear any speech. Please try again.", waiting_for_duration

    print(f"You: {text}", flush=True)
    timer_only = brain is None
    blocked = NON_ACTION.search(text) or NON_COMMAND.search(text)
    if blocked and (timer_only or re.search(r"\btimers?\b", text, re.I)):
        return "No timer started.", False
    seconds = requested_seconds(text)
    allow_duration = timer_only or waiting_for_duration
    shortcut = allow_duration and requested_seconds(text, duration_only=True) is not None
    clear_command = shortcut or bool(CANONICAL_TIMER.fullmatch(text))
    words = result.get("words") or []
    if seconds and clear_command and duration_confident(words, seconds):
        return respond(needle, brain, text, shortcut)
    if not timer_only and not shortcut and not TIMER_REQUEST.match(text):
        # Keep ordinary chat out of the repair pass, even if it mentions a duration.
        timer_word = re.search(r"\b(?:timers?|countdown|time[ -]?er|timel)\b", text, re.I)
        action = re.match(r"^(?:please\s+)?(?:start|set|begin)\b", text, re.I)
        if not seconds and (re.fullmatch(r"(?:seconds?|minutes?|hours?)[.!?]*", text, re.I)
                            or (timer_word and (action or re.search(r"\bseconds?\b", text, re.I)))):
            return "How long should I set the timer for?", True
        if blocked or not seconds:
            return respond(needle, brain, text, waiting_for_duration)
        if not timer_word and not action and not requested_seconds(text, duration_only=True):
            return respond(needle, brain, text, waiting_for_duration)
        if not likely_timer(brain, text):
            return "Did you mean a timer? If so, say just the duration.", True
        # Repaired commands still need a second transcription and explicit confirmation.
        print(f"Possible timer request: {seconds} seconds.", flush=True)
    if not seconds and TIMER_REQUEST.match(text):
        return respond(needle, brain, text, waiting_for_duration)

    # No numerical hints. Require agreement on both intent and duration before
    # acting on a weaker first pass. Disagreement needs a fresh duration.
    retry = whistle.transcribe(retry_audio(audio), language="en", keywords=TIMER_HINTS,
                               word_timestamps=True)
    alternative = retry.get("text", "").strip()
    if NON_ACTION.search(alternative) or NON_COMMAND.search(alternative):
        return "No timer started.", False
    other_seconds = requested_seconds(alternative)
    if seconds and other_seconds:
        if seconds != other_seconds:
            return "I heard two different times. Please repeat just the duration.", True
        other_clear = CANONICAL_TIMER.fullmatch(alternative) or (
            allow_duration and requested_seconds(alternative, duration_only=True) is not None
        )
        if (clear_command and other_clear and duration_confident(words, seconds, 0.30)
                and duration_confident(retry.get("words") or [], seconds, 0.20)):
            return respond(needle, brain, text, shortcut)
    if not seconds:
        if not other_seconds:
            return "Please say just the duration, like ten seconds.", True
        seconds = other_seconds
        print(f"Possible match: {alternative}", flush=True)

    # An ambiguous transcript is a suggestion only. Never guess a number
    # from a sound-alike or send an unconfirmed suggestion to a tool.
    if confirm is None:
        return "Please repeat just the duration.", True
    if not confirm(seconds):
        return "No timer started.", False
    return respond(needle, brain, f"Set a timer for {seconds} seconds.", False)


def say_answer(synth, answer, reply_path):
    print(f"Pico: {answer}", flush=True)
    voice_reply(synth, answer, reply_path)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--wav", type=Path, help="read one recorded WAV file instead of the microphone")
    parser.add_argument("--reply-wav", type=Path, help="save the latest spoken reply here instead of playing it")
    parser.add_argument("--timer-only", action="store_true", help="enable timers without loading the chat model")
    parser.add_argument("--mic", type=int, help="input device number from /mic")
    args = parser.parse_args()
    if args.wav is not None:
        if not args.wav.is_file():
            parser.error(f"WAV file not found: {args.wav}")
        if args.reply_wav is not None and args.wav.resolve() == args.reply_wav.resolve():
            parser.error("The input WAV and reply WAV need different paths.")

    try:
        import sounddevice
        from main import cactus, reply_language, set_timer, started_timers, timer_announcement
        from setup_voice import WHISTLE_WEIGHTS, load_heart_nano
    except ImportError as error:
        parser.exit(1, f"Pico voice setup is incomplete. {error}\n")

    reply_language.set("english")
    try:
        with ExitStack() as models:
            if not WHISTLE_WEIGHTS.is_file():
                raise FileNotFoundError("Whistle weights are missing. Run setup_voice.py first.")
            needle = load_needle([set_timer])
            models.callback(needle.close)
            whistle = cactus.Whistle(weights=WHISTLE_WEIGHTS)
            brain = None if args.timer_only else load_brain()
            if brain is not None:
                models.callback(brain.close)
            synth = load_heart_nano()
            audio_lock = threading.Lock()
            expiry_path = None
            if args.reply_wav:
                expiry_path = args.reply_wav.with_name(args.reply_wav.stem + "-expiry.wav")
                if args.wav and args.wav.resolve() == expiry_path.resolve():
                    parser.error("The expiry WAV would overwrite the input recording.")

            def announce_expiry(notice):
                # A timer can finish while Pico is talking or the microphone is open.
                # Wait for that audio to finish so the alert isn't transcribed.
                with audio_lock:
                    try:
                        voice_reply(synth, notice, expiry_path)
                    except (RuntimeError, OSError, sounddevice.PortAudioError) as error:
                        print(f"Could not play the timer alert: {error}", flush=True)

            announcer_token = timer_announcement.set(announce_expiry)
            models.callback(timer_announcement.reset, announcer_token)

            if args.wav is not None:
                timers = []
                token = started_timers.set(timers)
                try:
                    answer, _ = process_turn(whistle, needle, brain, args.wav, False)
                    with audio_lock:
                        say_answer(synth, answer, args.reply_wav)
                    for timer in timers:
                        if timer.is_alive():
                            print("Waiting for the timer. Press Ctrl+C to exit early.", flush=True)
                            timer.join()
                finally:
                    started_timers.reset(token)
                return

            mode = " (timers only)" if args.timer_only else " (chat + LFM timer repair)"
            print(f"Pico voice is ready{mode}. Speak English. Timers stop when Pico exits.")
            if args.timer_only:
                print('You can say just "ten seconds". For an uncertain duration, type y to confirm.')
            device = args.mic
            waiting_for_duration = False
            while True:
                mic = sounddevice.query_devices(device, kind="input")["name"]
                command = input(f"Mic: {mic} | Enter to talk, /mic to switch, /quit to exit. ").strip()
                if command.casefold() in {"/quit", "/exit"}:
                    break
                if command.casefold() == "/mic":
                    device = choose_mic(sounddevice, device)
                    continue
                if command:
                    continue
                try:
                    with audio_lock:
                        audio = record_turn(sounddevice, device)
                    answer, waiting_for_duration = process_turn(
                        whistle, needle, brain, audio, waiting_for_duration, confirm_duration,
                    )
                    with audio_lock:
                        say_answer(synth, answer, args.reply_wav)
                except (RuntimeError, OSError, sounddevice.PortAudioError) as error:
                    print(f"Pico: {error}", flush=True)
    except (EOFError, KeyboardInterrupt):
        print()
    except (ImportError, RuntimeError, OSError, wave.Error, sounddevice.PortAudioError) as error:
        parser.exit(1, f"Pico: {error}\n")


if __name__ == "__main__":
    main()
