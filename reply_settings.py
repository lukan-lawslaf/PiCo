"""Pico's reply language and LFM decoding defaults."""

import re
import unicodedata

CHAT_TEMPERATURE = 0.1
RECEIPT_TEMPERATURE = 0.0
MAX_TOKENS = 96
TOP_K = 50
REPEAT_PENALTY = 1.05
DEFAULT_LANGUAGE = "english"

LANGUAGE_PROMPTS = {
    "hinglish": (
        "Tum Pico ho. Har jawab Roman Hinglish mein likho. Sirf Latin letters use karo. "
        "User English mein pooche tab bhi isi style mein jawab do."
    ),
    "english": (
        "You are Pico. Always answer in plain English, even when the question uses another language."
    ),
}

_HINDI_WORDS = set(
    "aap aaj aata agar aur bahut bhai bhi chahiye ek gaya hain hai ho hoon hum isliye "
    "ka kaise kar karo ke ki ko kya kyunki lag laga liye mein mujhe nahi paani sakta sakte "
    "se shuru toh tum yeh".split()
)
_OTHER_LANGUAGE_CUES = set(
    "bonjour hola gracias merci puedo ayudarte peux suis votre usted para "
    "guten kann ihnen ciao grazie posso aiutarti".split()
)


def matches_language(answer, language):
    """Catch obvious drift. Latin-script language recognition is necessarily approximate."""
    if not answer or any(ch.isalpha() and "LATIN" not in unicodedata.name(ch, "")
                         for ch in answer):
        return False
    words = re.findall(r"[a-z]+", answer.lower())
    hindi = _HINDI_WORDS.intersection(words)
    if language == "hinglish":
        return bool(hindi) or len(words) < 3
    return len(hindi) < 2 and not (
        words and words[0] in {"bonjour", "hola", "guten", "ciao"}
        or len(_OTHER_LANGUAGE_CUES.intersection(words)) >= 2
    )

# Show the small model the requested output style even for cross-language input.
EXAMPLES = {
    "hinglish": (
        ("Hi", "Haan bhai, bolo! Kya madad chahiye?"),
        ("What is ice?", "Ice jama hua paani hai."),
        ("What can you do?", "Main timer laga sakta hoon aur sawaalon ke jawab de sakta hoon."),
    ),
    "english": (
        ("Namaste bhai", "Hello! How can I help?"),
        ("Tum kya kar sakte ho?", "I can start a timer and answer questions."),
    ),
}
