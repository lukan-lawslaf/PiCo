"""Local model loading for the Pico text loop and its RAM benchmark."""

import os
from pathlib import Path
from reply_settings import CHAT_TEMPERATURE, MAX_TOKENS, REPEAT_PENALTY, TOP_K


ROOT = Path(__file__).resolve().parent


def prepare_runtime():
    """Use the project cache and prevent Hugging Face and Cactus telemetry requests."""
    cache = ROOT / ".cache"
    os.environ.update(
        XDG_CACHE_HOME=str(cache),
        HF_HOME=str(cache / "huggingface"),
        HF_HUB_OFFLINE="1",
        HF_HUB_DISABLE_TELEMETRY="1",
        CACTUS_TELEMETRY="0",
        CACTUS_NO_CLOUD_TELE="1",
    )


def load_needle(tools):
    prepare_runtime()
    import cactus
    from cactus.agent import fetch

    # The SDK otherwise makes a best-effort download registration on each load.
    weights = Path(fetch.cache_dir(3)) / fetch.base_weights(3)
    if not weights.is_file():
        raise FileNotFoundError(f"Needle 3 is missing from the Pico cache: {weights}")
    os.environ["CACTUS_NEEDLE_WEIGHTS"] = str(weights)
    library = Path(fetch.engine_cache_dir()) / fetch.lib_name()
    if not library.is_file():
        raise FileNotFoundError(f"The cached Needle engine is missing: {library}")
    os.environ["CACTUS_LIB_PATH"] = str(library)
    return cactus.Cactus(tools=tools, stateless=True)


def load_brain():
    """Use GGUF on the Windows test machine and the supplied Cactus library on ARM."""
    prepare_runtime()
    library = os.getenv("PICO_LFM_LIBRARY")
    if library:
        return CactusBrain(library, ROOT / ".models" / "lfm2.5-350m-int4")
    import sysconfig
    if sysconfig.get_platform() == "win-amd64":
        from gguf_brain import GGUFBrain
        return GGUFBrain(ROOT)
    raise RuntimeError("Set PICO_LFM_LIBRARY to a compatible ARM Cactus general engine library.")


class CactusBrain:
    """Bind the general engine separately from cactus-compute's Needle DLL."""

    def __init__(self, library, model):
        import ctypes as c

        if not (model / "config.txt").is_file():
            raise FileNotFoundError(f"LFM weights are missing: {model}")
        self.lib = c.CDLL(str(Path(library).resolve(strict=True)))
        # Check for the general ABI before calling either engine's cactus_init.
        if not hasattr(self.lib, "cactus_destroy"):
            raise RuntimeError("PICO_LFM_LIBRARY must point to the Cactus general engine.")
        self.lib.cactus_destroy.argtypes = [c.c_void_p]
        self.lib.cactus_destroy.restype = None
        self.lib.cactus_init.argtypes = [c.c_char_p, c.c_char_p, c.c_bool]
        self.lib.cactus_init.restype = c.c_void_p
        self.lib.cactus_complete.argtypes = [
            c.c_void_p, c.c_char_p, c.POINTER(c.c_char), c.c_size_t,
            c.c_char_p, c.c_char_p, c.c_void_p, c.c_void_p, c.c_void_p, c.c_size_t,
        ]
        self.lib.cactus_complete.restype = c.c_int
        self.handle = self.lib.cactus_init(os.fsencode(model), None, False)
        if not self.handle:
            raise RuntimeError(f"Cactus could not initialize the LFM bundle at {model}")

    def reply(self, messages, temperature=CHAT_TEMPERATURE):
        import ctypes
        import json

        response = ctypes.create_string_buffer(65536)
        options = {"temperature": temperature, "max_tokens": MAX_TOKENS, "top_k": TOP_K,
                   "repetition_penalty": REPEAT_PENALTY, "auto_handoff": False}
        rc = self.lib.cactus_complete(
            self.handle, json.dumps(messages, ensure_ascii=False).encode(),
            response, len(response), json.dumps(options).encode(),
            None, None, None, None, 0,
        )
        if not response.value:
            raise RuntimeError(f"Cactus returned an empty completion (status {rc}).")
        result = json.loads(response.value)
        if rc < 0 or not result.get("success") or result.get("cloud_handoff"):
            raise RuntimeError(result.get("error") or "Local LFM completion failed.")
        return result["response"].strip()

    def close(self):
        if self.handle:
            self.lib.cactus_destroy(self.handle)
            self.handle = None


def reply(brain, messages, temperature=CHAT_TEMPERATURE):
    return brain.reply(messages, temperature=temperature)
