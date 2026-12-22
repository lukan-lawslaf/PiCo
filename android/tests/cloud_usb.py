"""Run Pico's optional OpenRouter smoke check over a verified ADB USB connection."""

import argparse
from hmac import compare_digest
import os
from pathlib import Path
from queue import Empty, Queue
import re
import secrets
import socket
import subprocess
from threading import Thread
import time

from openrouter_smoke import credentials


READY = b"INSTRUMENTATION_STATUS: cloud_usb_ready="
SUMMARY = b"INSTRUMENTATION_RESULT: cloud_usb="
CODE = b"INSTRUMENTATION_CODE: "
RUNNER = "dev.pico.assistant.check/.Probe"


class SmokeError(Exception):
    pass


def child_environment():
    private = {"openrouter_api_key", "open_router", "gemini_key", "gemini_api_key", "google_api_key", "adb_trace", "adb_server_socket",
               "android_adb_server_address", "android_adb_server_port"}
    return {name: value for name, value in os.environ.items() if name.lower() not in private}


def adb_output(command, environment, failure):
    try:
        result = subprocess.run(command, env=environment, stdin=subprocess.DEVNULL,
                                stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, timeout=10)
    except (OSError, subprocess.TimeoutExpired):
        raise SmokeError(failure) from None
    if result.returncode:
        raise SmokeError(failure)
    return result.stdout.strip()


def instrument_records(stream, records):
    try:
        while line := stream.readline(4096):
            if line.startswith((READY, SUMMARY, CODE)):
                records.put(line.rstrip(b"\r\n"))
    except (OSError, ValueError):
        pass
    finally:
        records.put(None)


def next_record(records, deadline, failure):
    try:
        return records.get(timeout=max(0, deadline - time.monotonic()))
    except Empty:
        raise SmokeError(failure) from None


def device_nonce(records):
    deadline = time.monotonic() + 30
    failure = "The USB instrumentation did not announce a valid handshake."
    while (line := next_record(records, deadline, failure)) is not None:
        if line.startswith(READY):
            challenge = line[len(READY):]
            if re.fullmatch(rb"[A-Za-z0-9_-]{22}", challenge):
                return challenge
            break
    raise SmokeError(failure)


def receive(peer, length):
    value = bytearray()
    deadline = time.monotonic() + 5
    while len(value) < length:
        remaining = deadline - time.monotonic()
        if remaining <= 0:
            raise SmokeError("The USB handshake timed out.")
        peer.settimeout(remaining)
        chunk = peer.recv(length - len(value))
        if not chunk:
            raise SmokeError("The USB handshake did not complete.")
        value.extend(chunk)
    return bytes(value)


def transfer_key(port, challenge, client_nonce, key):
    try:
        with socket.create_connection(("127.0.0.1", port), timeout=5) as peer:
            if not compare_digest(receive(peer, len(challenge)), challenge):
                raise SmokeError("The USB instrumentation challenge did not match.")
            peer.sendall(client_nonce.encode("ascii"))
            if receive(peer, 1) != b"\x01":
                raise SmokeError("The USB instrumentation rejected the handshake.")
            peer.sendall(len(key).to_bytes(2, "big") + key)
    except OSError:
        raise SmokeError("The USB credential transfer did not complete.") from None


def result_summary(records, key):
    deadline = time.monotonic() + 180
    summary = None
    code = None
    failure = "The USB instrumentation did not return a successful test result."
    while (line := next_record(records, deadline, failure)) is not None:
        if line.startswith(SUMMARY):
            summary = line[len(SUMMARY):]
        elif line.startswith(CODE):
            code = line[len(CODE):]
    if (code != b"-1" or summary is None or key in summary or b"sk-or-" in summary
            or not re.fullmatch(rb"[A-Za-z0-9= -]{1,256}", summary)):
        raise SmokeError(failure)
    return summary.decode("ascii")


def run(adb, serial, save, gemini=False):
    environment = child_environment()
    base = [adb, "-H", "127.0.0.1", "-P", "5037"]
    device = [*base, "-s", serial]
    usb_failure = "ADB could not verify the requested serial as the only connected USB device."
    if adb_output([*base, "-d", "get-serialno"], environment, usb_failure) != serial.encode("ascii"):
        raise SmokeError(usb_failure)

    try:
        if gemini:
            from gemini_models import credentials as gemini_credentials
            key = gemini_credentials().encode("ascii")
        else:
            key = credentials().encode("ascii")
    except (OSError, UnicodeError, SystemExit):
        raise SmokeError("No valid provider credential was found.") from None
    pattern = rb"[A-Za-z0-9_.-]{16,256}" if gemini else rb"sk-or-[A-Za-z0-9_-]{1,506}"
    if not re.fullmatch(pattern,key) or (gemini and key.startswith(b"sk-or-")):
        raise SmokeError("No valid provider credential was found.")

    name = "pico-cloud-" + secrets.token_hex(16)
    client_nonce = secrets.token_urlsafe(16)
    forward = adb_output([*device, "forward", "tcp:0", "localabstract:" + name], environment,
                         "ADB could not create the USB forward.")
    if not re.fullmatch(rb"[0-9]{1,5}", forward) or not 1 <= int(forward) <= 65535:
        raise SmokeError("ADB did not return a valid forwarding port.")
    port = int(forward)
    runner = None
    try:
        command = [*device, "shell", "am", "instrument", "-w", "-r", "-e", "suite", "cloudusb",
                   "-e", "socket", name, "-e", "client", client_nonce, "-e", "provider", "gemini" if gemini else "router",
                   "-e", "save", "yes" if save else "no", RUNNER]
        runner = subprocess.Popen(command, env=environment, stdin=subprocess.DEVNULL,
                                  stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
        records = Queue()
        Thread(target=instrument_records, args=(runner.stdout, records), daemon=True).start()
        transfer_key(port, device_nonce(records), client_nonce, key)
        summary = result_summary(records, key)
        if runner.wait(timeout=5):
            raise SmokeError("The USB instrumentation command did not complete successfully.")
    finally:
        try:
            if runner is not None:
                if runner.poll() is None:
                    runner.kill()
                    runner.wait(timeout=5)
                runner.stdout.close()
        finally:
            adb_output([*device, "forward", "--remove", f"tcp:{port}"], environment,
                       "ADB could not remove the temporary USB forward.")
    return summary


def main():
    sdk = Path(os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT")
               or Path.home() / "AppData/Local/Android/Sdk")
    adb_name = "adb.exe" if os.name == "nt" else "adb"
    sdk_adb = sdk / "platform-tools" / adb_name
    default_adb = str(sdk_adb) if sdk_adb.is_file() else adb_name
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Serial of the attached USB phone.")
    parser.add_argument("--adb", default=default_adb, help="Path to the Android Debug Bridge executable.")
    parser.add_argument("--save", action="store_true", help="Save the credential in Pico after the check.")
    parser.add_argument("--gemini", action="store_true", help="Provision the Google key separately, without starting capture.")
    args = parser.parse_args()
    if not re.fullmatch(r"[A-Za-z0-9._-]{1,128}", args.serial) or args.serial.startswith("sk-or-"):
        raise SmokeError("A valid USB device serial is required.")
    summary = run(args.adb, args.serial, args.save, args.gemini)
    print(summary)
    return int(any(field.partition("=")[2] in {"false", "fail", "failed"} for field in summary.split()))


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except SmokeError as failure:
        raise SystemExit(str(failure)) from None
    except (OSError, subprocess.SubprocessError, KeyboardInterrupt):
        raise SystemExit("The USB smoke test did not complete.") from None
