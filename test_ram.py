"""Measure Pico's resident memory after the first inference on each model."""

import psutil


def resident_bytes(process):
    """Sum the resident memory of Pico and its live child processes."""
    total = process.memory_info().rss
    for child in process.children(recursive=True):
        try:
            total += child.memory_info().rss
        except psutil.NoSuchProcess:
            # A short-lived worker can exit between listing and measuring it.
            continue
    return total


def print_snapshot(label, process):
    megabytes = resident_bytes(process) / 1_000_000
    print(f"{label:<49} {megabytes:8.2f} MB", flush=True)


def main():
    process = psutil.Process()
    print("Resident RAM snapshots (summed process-tree RSS, decimal MB).")
    print("Shared pages can count toward each process that maps them.")
    print_snapshot("Python baseline (before Cactus imports)", process)

    from pico_runtime import load_brain, load_needle, prepare_runtime, reply

    prepare_runtime()
    from cactus import tool

    @tool
    def set_timer(seconds: int):
        """Set a timer for the specified number of seconds."""
        return {"seconds": seconds}

    from contextlib import closing

    with load_needle([set_timer]) as needle:
        routing = needle.complete("Set a timer for 10 seconds")
        if not routing["success"]:
            raise RuntimeError(f"Needle warm-up failed: {routing['error']}")
        print_snapshot("Needle only (after first routing call)", process)

        with closing(load_brain()) as brain:
            messages = [{"role": "user", "content": "What is 2 + 2? Answer in one sentence."}]
            if not reply(brain, messages).strip():
                raise RuntimeError("LFM warm-up returned an empty response")
            print_snapshot("Needle + LFM (after first LFM reply)", process)


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError) as error:
        raise SystemExit(f"Benchmark incomplete: {error}")
