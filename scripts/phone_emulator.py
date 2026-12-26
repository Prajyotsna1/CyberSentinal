#!/usr/bin/env python3
"""Launch an isolated M4 AVD. Keep Android 16's call-control OKs out of call-list replies."""
import argparse
import os
from pathlib import Path
import re
import select
import signal
import socket
import subprocess
import time

# These Android 16 ranchu RadioVoice methods submit a command and return without
# reading its OK. getCurrentCalls accepts a bare OK as a genuine empty list.
# See docs/M4_GSM.md. Never consume a response to AT+CLCC, even a bare OK.
CALL_CONTROLS = {b"ATA": "answer", b"AT+CHLD=2": "switch", b"ATH": "release",
                 b"AT+CHLD=0": "release", b"AT+CHLD=1": "release"}
CALL_CONTROLS.update({f"AT+CHLD=1{i}".encode(): "release" for i in range(1, 8)})
LIMIT = 65536


class ModemLink:
    """One outstanding AT command. Keep unsolicited events and errors intact."""

    def __init__(self, to_modem, to_radio, report):
        self.to_modem, self.to_radio, self.report = to_modem, to_radio, report
        self.requests = bytearray()
        self.replies = bytearray()
        self.pending = None
        self.deadline = None

    def request(self, chunk):
        self.requests.extend(chunk)
        self._send_next()

    def _send_next(self):
        if len(self.requests) > LIMIT:
            raise RuntimeError("Modem request buffer exceeded")
        if self.pending is not None or b"\r" not in self.requests:
            return
        line, _, self.requests = self.requests.partition(b"\r")
        # Retain only the command class, never a number or message.
        self.pending = CALL_CONTROLS.get(bytes(line), "other")
        self.deadline = time.monotonic() + 5
        self.to_modem(bytes(line) + b"\r")

    def response(self, chunk):
        self.replies.extend(chunk)
        if len(self.replies) > LIMIT:
            raise RuntimeError("Modem response buffer exceeded")
        forward = bytearray()
        while b"\r" in self.replies:
            line, _, self.replies = self.replies.partition(b"\r")
            # The simulator also uses a prompt to end the command before an SMS payload.
            terminal = line in (b"OK", b"ERROR", b"> ") or line.startswith((b"+CME ERROR:", b"+CMS ERROR:"))
            if line == b"OK" and self.pending in CALL_CONTROLS.values():
                self.report(self.pending)
            else:
                forward.extend(line + b"\r")
            if terminal:
                self.pending = self.deadline = None
        if forward:
            self.to_radio(bytes(forward))
        self._send_next()

    def check_timeout(self):
        if self.deadline is not None and time.monotonic() > self.deadline:
            raise RuntimeError("Modem failed to finish its command")


def relay(guest, modem):
    for endpoint in (guest, modem):
        endpoint.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        endpoint.settimeout(5)
    link = ModemLink(modem.sendall, guest.sendall, lambda kind: print("M4 modem acknowledged", kind, flush=True))
    while True:
        ready, _, _ = select.select([guest, modem], [], [], 1)
        link.check_timeout()
        for endpoint in ready:
            data = endpoint.recv(16384)
            if not data:
                return
            if endpoint is guest:
                link.request(data)
            else:
                link.response(data)


def launch(command):
    # The emulator creates its own simulator on ::1. Override just the guest
    # character device's port, leaving the console's 'gsm' commands untouched.
    with socket.socket(socket.AF_INET6) as listener:
        listener.bind(("::1", 0))
        listener.listen(1)
        listener.settimeout(1)
        with socket.socket(socket.AF_INET6) as reserve:
            reserve.bind(("::1", 0))
            port = reserve.getsockname()[1]
        command += ["-modem-simulator-port", str(port), "-qemu", "-set",
                    f"chardev.modem.port={listener.getsockname()[1]}"]
        with subprocess.Popen(command) as emulator:
            try:
                deadline = time.monotonic() + 45
                while emulator.poll() is None:
                    if time.monotonic() >= deadline:
                        raise RuntimeError("Emulator did not attach its modem")
                    try:
                        guest, _ = listener.accept()
                    except socket.timeout:
                        continue
                    with guest, socket.create_connection(("::1", port), timeout=5) as modem:
                        listener.close()
                        print("M4 Android 16 modem connected", flush=True)
                        relay(guest, modem)
                    return emulator.wait(timeout=20)
                raise RuntimeError("Emulator exited before connecting its modem")
            finally:
                if emulator.poll() is None:
                    emulator.terminate()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("avd", help="Disposable M47_ AVD name")
    parser.add_argument("--port", type=int, required=True, help="Unused even emulator console port")
    parser.add_argument("--gpu", choices=("host", "swiftshader"), default="swiftshader",
                        help="Use host graphics to reduce CPU load on high-resolution AVDs")
    args = parser.parse_args()
    if not re.fullmatch(r"M47_[a-zA-Z0-9_-]+", args.avd) or args.port not in range(5554, 5683, 2):
        parser.error("Use a disposable M47_ AVD and an even emulator port from 5554 to 5682")
    if not os.environ.get("ANDROID_HOME"):
        parser.error("Set ANDROID_HOME to the SDK containing the AVD image")
    sdk = Path(os.environ["ANDROID_HOME"])
    user = Path(os.environ.get("ANDROID_USER_HOME", Path.home() / ".android"))
    home = Path(os.environ.get("ANDROID_AVD_HOME", user / "avd"))
    avd = home / (args.avd + ".ini")
    if not avd.is_file():
        parser.error("Disposable AVD not found")
    location = re.search(r"^path=(.+)$", avd.read_text(), re.MULTILINE)
    if not location:
        parser.error("No AVD path")
    config = (Path(location.group(1)) / "config.ini").read_text()
    image = re.search(r"^image\.sysdir\.1\s*=\s*(.+)$", config, re.MULTILINE)
    if not image:
        parser.error("No AVD image")
    directory = sdk / image.group(1).strip()
    command = [str(sdk / "emulator/emulator"), "-avd", args.avd, "-port", str(args.port),
               "-no-snapshot", "-no-window", "-no-boot-anim", "-no-audio", "-gpu", args.gpu, "-cores", "2"]
    if directory == sdk / "system-images/android-35/default/arm64-v8a":
        os.execv(command[0], command)
    if directory != sdk / "system-images/android-36/default/arm64-v8a" or \
            "ro.build.id=BE2A.250530.026.D1" not in (directory / "build.prop").read_text().splitlines():
        parser.error("Use the tested default arm64 Android 15 or Android 16 image")
    signal.signal(signal.SIGTERM, signal.default_int_handler)
    return launch(command)


if __name__ == "__main__":
    raise SystemExit(main())
