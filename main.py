"""Run Pico's local text assistant and timer tool."""

import argparse
import json
import re
import threading
from contextlib import ExitStack
from contextvars import ContextVar
from decimal import Decimal

from pico_runtime import load_brain, load_needle, prepare_runtime, reply
from reply_settings import (
    CHAT_TEMPERATURE, DEFAULT_LANGUAGE, EXAMPLES, LANGUAGE_PROMPTS, RECEIPT_TEMPERATURE,
    matches_language,
)

prepare_runtime()
import cactus


CHAT_PROMPT = (
    "Answer the question directly in one or two short sentences. If unsure, say so. "
    "No device action was performed this turn."
)
reply_language = ContextVar("reply_language", default=DEFAULT_LANGUAGE)
started_timers = ContextVar("started_timers", default=None)
timer_announcement = ContextVar("timer_announcement", default=None)
NON_ACTION = re.compile(
    r"\b(?:do not|don['’]t|never|mat|nahi|nahin|if|unless|whether|pretend|imagine)\b"
    r"|\b(?:cancel|stop|pause|clear|remove)\s+(?:the\s+)?timer\b"
    r"|\b(?:only when|only after|as soon as)\b"
    r"|[.?!]\s+(?:how|why|what|when|can I|should I)\b",
    re.IGNORECASE,
)
NUMBER_WORDS = {
    word: value for value, word in enumerate(
        "zero one two three four five six seven eight nine ten eleven twelve thirteen "
        "fourteen fifteen sixteen seventeen eighteen nineteen twenty".split()
    )
}
NUMBER_WORDS.update(a=1, an=1, ek=1, do=2, teen=3, chaar=4, paanch=5, das=10)
NUMBER_WORDS.update(thirty=30, forty=40, fifty=50, sixty=60, seventy=70, eighty=80, ninety=90)
NUMBER_PART = rf"(?:{'|'.join(NUMBER_WORDS)}|hundred|thousand|million|billion|half|quarter)"
AMOUNT = rf"(?:negative\s+|minus\s+|-)?(?:\d+(?:\.\d+)?|{NUMBER_PART}(?:[-\s]+(?:and\s+)?{NUMBER_PART})*)"
UNIT = r"(?:hours?|hrs?|minutes?|mins?|seconds?|secs?)"
DURATION_TEXT = rf"{AMOUNT}\s*-?\s*{UNIT}\b"
DURATION_SEQUENCE = rf"{DURATION_TEXT}(?:(?:,\s*(?:and\s+)?|\s+(?:(?:and|aur)\s+)?){DURATION_TEXT})*"
POLITE_PREFIX = r"(?:please,?\s+)?(?:(?:can|could|will|would)\s+you\s+)?(?:please,?\s+)?"
SET_ACTION = r"(?:set|start|create|run|put(?:\s+on)?)\s+(?:(?:me|a|an|the|my|another)\s+)*"
HINGLISH_ACTION = r"timer\s+(?:lagao|laga\s+do|set\s+karo|start\s+karo)\b"
TIMER_REQUEST = re.compile(
    rf"^{POLITE_PREFIX}(?:{SET_ACTION}(?:{DURATION_TEXT}[-\s]+)?timer\b"
    rf"|(?:{DURATION_TEXT}\s+ka\s+)?{HINGLISH_ACTION}|timer(?:\s+(?:for|of)\b|[.!?]*$))",
    re.IGNORECASE,
)
CANONICAL_TIMER = re.compile(
    rf"{POLITE_PREFIX}(?:(?:{SET_ACTION})?timer\s+(?:for|of)\s+{DURATION_SEQUENCE}"
    rf"|{SET_ACTION}{DURATION_TEXT}[-\s]+timer|{DURATION_TEXT}\s+ka\s+{HINGLISH_ACTION})"
    r"(?:[ ,]+(?:please|na))?[.!?]*",
    re.IGNORECASE,
)
DURATION = re.compile(
    rf"(?<![\w.,/-])(?P<amount>{AMOUNT})\s*-?\s*(?P<unit>{UNIT})\b",
    re.IGNORECASE,
)
DURATION_RANGE = re.compile(r"\d\s*(?:[-–—/]|to|or)\s*$", re.IGNORECASE)
DURATION_PREFIX = re.compile(r"(?:for|make it)\s*", re.IGNORECASE)
DURATION_SUFFIX = re.compile(r"\s*(?:please|ka)?[.!?]*", re.IGNORECASE)


@cactus.tool
def set_timer(seconds: int) -> dict:
    """Start a countdown for the exact duration the user requested.

    Args:
        seconds: The user-specified duration in whole seconds, greater than zero.
    """
    if type(seconds) is not int or not 0 < seconds <= threading.TIMEOUT_MAX:
        raise ValueError("A timer needs a positive duration in whole seconds.")

    notice = (f"{seconds} second ka timer khatam ho gaya."
              if reply_language.get() == "hinglish" else f"Your {seconds}-second timer is up.")
    # Capture the voice session here because the timer runs on a different thread.
    announce = timer_announcement.get()

    def expire():
        print(f"\nPico: {notice}", flush=True)
        if announce is not None:
            announce(notice)

    timer = threading.Timer(seconds, expire)
    timer.daemon = True
    timer.start()
    active = started_timers.get()
    if active is not None:
        active.append(timer)
    return {"status": "started", "seconds": seconds}


def requested_seconds(text: str, duration_only: bool = False) -> int | None:
    """Find one unambiguous duration that can be represented in whole seconds."""
    matches = list(DURATION.finditer(text))
    if not matches or DURATION_RANGE.search(text[:matches[0].start()]):
        return None
    if duration_only:
        prefix = text[:matches[0].start()]
        suffix = text[matches[-1].end():]
        if (prefix and not DURATION_PREFIX.fullmatch(prefix)) or not DURATION_SUFFIX.fullmatch(suffix):
            return None

    total = Decimal(0)
    previous_end = matches[0].start()
    previous_unit = float("inf")
    for match in matches:
        connector = text[previous_end:match.start()].strip().casefold()
        if connector not in {"", ",", "and", ", and", "aur"}:
            return None
        unit = {"h": 3600, "m": 60, "s": 1}[match["unit"][0].lower()]
        if unit >= previous_unit:
            return None
        amount = match["amount"].lower()
        # In "a ten second timer" the article belongs to the timer, not the number.
        amount = re.sub(r"^(?:a|an)\s+(?=[a-z])", "", amount)
        if amount.startswith(("-", "negative", "minus")):
            return None
        value = NUMBER_WORDS.get(amount, amount)
        if not amount[0].isdigit() and value == amount:
            words = re.split(r"[-\s]+", amount)
            first, last = NUMBER_WORDS.get(words[0], 0), NUMBER_WORDS.get(words[-1], 0)
            if len(words) != 2 or first < 20 or not 0 < last < 10:
                return None
            value = first + last
        total += Decimal(value) * unit
        previous_end = match.end()
        previous_unit = unit

    if 0 < total <= threading.TIMEOUT_MAX and total == total.to_integral_value():
        return int(total)
    return None


def accepts_timer(route: dict, seconds: int) -> bool:
    calls = route.get("function_calls", [])
    if not route.get("success", True) or len(calls) != 1:
        return False
    if (route.get("validation") or {}).get("ungrounded"):
        return False
    call = calls[0]
    proposed_seconds = call.get("arguments", {}).get("seconds")
    return call.get("name") == "set_timer" and type(proposed_seconds) is int and proposed_seconds == seconds


def respond(needle, brain, text: str, waiting_for_duration: bool) -> tuple[str, bool]:
    language = reply_language.get()
    hinglish = language == "hinglish"
    timer_request = bool(TIMER_REQUEST.match(text)) and not NON_ACTION.search(text)
    seconds = requested_seconds(text) if timer_request else None
    clarification_seconds = requested_seconds(text, duration_only=True) if waiting_for_duration else None
    if clarification_seconds is not None:
        seconds = clarification_seconds
        timer_request = True

    route = needle.complete(text)
    if timer_request and seconds is None:
        if hinglish:
            return "Kitne seconds ka timer lagaoon?", True
        return "How long should I set the timer for?", True

    prompt = CHAT_PROMPT
    confirmation = None
    if seconds is not None:
        accepted = accepts_timer(route, seconds)
        # A complete command or duration answer can be safely retried in whole seconds.
        if not accepted and (
            clarification_seconds is not None or CANONICAL_TIMER.fullmatch(text)
        ):
            unit = "second" if seconds == 1 else "seconds"
            normalized = f"Set a timer for {seconds} {unit}."
            if normalized != text:
                accepted = accepts_timer(needle.complete(normalized), seconds)
        if accepted:
            result = set_timer(seconds)
            prompt = (
                "You are Pico. A real countdown just started. Tell the user it started, "
                "in one short sentence. Include the exact number of seconds. "
                f"The timer tool returned this result: {json.dumps(result)}."
            )
            unit = "second" if result["seconds"] == 1 else "seconds"
            confirmation = f"Timer started for {result['seconds']} {unit}."
            if hinglish:
                confirmation = f"{result['seconds']} second ka timer shuru ho gaya."
        else:
            prompt += " The timer request did not start a timer. Say you couldn't start it."
            confirmation = "Timer shuru nahi ho paaya." if hinglish else "I couldn't start the timer."

    if brain is None:
        return confirmation or ("Chat ke liye LFM chahiye. Abhi sirf timers chal rahe hain."
                                if hinglish else "Chat needs the LFM model. This session runs timers only."), False

    messages = [{"role": "system", "content": LANGUAGE_PROMPTS[language] + " " + prompt}]
    if confirmation is None:
        for question, example in EXAMPLES[language]:
            messages.extend([{"role": "user", "content": question},
                             {"role": "assistant", "content": example}])
    messages.append({"role": "user", "content": text})
    try:
        temperature = RECEIPT_TEMPERATURE if confirmation else CHAT_TEMPERATURE
        answer = reply(brain, messages, temperature=temperature).strip()
    except RuntimeError:
        if confirmation is None:
            raise
        answer = confirmation
    if confirmation is not None:
        if not accepted:
            return confirmation, False
        # Keep the factual tool receipt if the small model drops the time or status.
        stated = requested_seconds(answer)
        started = re.search(r"\b(started|is set|running|begun|shuru|chalu|lag gaya)\b", answer, re.I)
        refused = re.search(r"\b(?:not|couldn't|cannot|unable|failed)\b", answer, re.I)
        if ("\n" in answer or "short sentence" in answer.lower() or not matches_language(answer, language)
                or stated != seconds or not started or refused or NON_ACTION.search(answer)):
            return confirmation, False
    elif not matches_language(answer, language):
        messages[0]["content"] += (" Har jawab aise likho: 'Haan, main madad kar sakta hoon.'"
                                   if hinglish else " Write the answer entirely in English.")
        answer = reply(brain, messages, temperature=0.0).strip()
        if not matches_language(answer, language):
            return ("Main is sawaal ka saaf Hinglish jawab nahi de paaya." if hinglish
                    else "I couldn't give a clear answer in English."), False
    fallback = "Main jawab nahi de paaya." if hinglish else "I couldn't generate a reply."
    return answer or confirmation or fallback, False


def chat_loop(needle, brain) -> None:
    waiting_for_duration = False
    mode = " (timers only)" if brain is None else ""
    print(f"Pico is ready{mode}. Reply language: {reply_language.get()}. "
          "Type /quit to exit. Timers stop when Pico exits.")
    while True:
        try:
            text = input("You: ").strip()
        except (EOFError, KeyboardInterrupt):
            print()
            break
        if text.casefold() in {"/quit", "/exit"}:
            break
        if not text:
            continue
        try:
            answer, waiting_for_duration = respond(needle, brain, text, waiting_for_duration)
        except RuntimeError as error:
            print(f"Pico: {error}")
            continue
        print(f"Pico: {answer}", flush=True)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--timer-only", action="store_true", help="run timers without the LFM chat model")
    parser.add_argument("--language", choices=LANGUAGE_PROMPTS, default=DEFAULT_LANGUAGE,
                        help="reply language for the entire session (default: %(default)s)")
    args = parser.parse_args()
    reply_language.set(args.language)
    with ExitStack() as models:
        try:
            needle = load_needle([set_timer])
            models.callback(needle.close)
            brain = None if args.timer_only else load_brain()
            if brain is not None:
                models.callback(brain.close)
        except (ImportError, OSError, RuntimeError) as error:
            parser.exit(1, f"Pico: {error}\n")
        chat_loop(needle, brain)


if __name__ == "__main__":
    main()
