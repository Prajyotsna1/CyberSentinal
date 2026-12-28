"""Scan tracked Git blobs for corruption or compare Android release inputs to Git."""
import argparse
import hashlib
import io
from pathlib import Path
import re
import shutil
import subprocess
import tarfile

INPUTS = ("app/src", "app/build.gradle.kts", "app/proguard-rules.pro", "gradle", "gradlew",
          "gradlew.bat", "build.gradle.kts", "gradle.properties", "settings.gradle.kts",
          "backend/test/summary.json", "LICENSE", "THIRD_PARTY_NOTICES.md",
          "scripts/check-standard.sh", "scripts/check-packages.py", "scripts/prepare-release.py",
          "scripts/check-release.py", "scripts/release-source.py", "scripts/test-release.py",
          "scripts/advance-release.py", "scripts/release-delivery.py", "scripts/release-qualification.py",
          "scripts/evaluate-media.py", "scripts/evaluate-pilot.py")
TEXT = {".kt", ".kts", ".java", ".gradle", ".properties", ".toml", ".xml", ".json", ".pro",
        ".py", ".sh", ".cpp", ".h", ".c", ".bat", ".md", ".js", ".mjs", ".rules"}


def git(root, *args, data=None):
    return subprocess.check_output(["git", "--no-replace-objects", *args], input=data, cwd=root)


def fingerprint(name, data, executable):
    suffix = Path(name).suffix.lower()
    text = suffix in TEXT or name in ("LICENSE", "gradlew")
    if (text and (b"\0" in data or not data.strip())) or (data and not data.strip(b"\0")):
        raise ValueError(f"Empty or NUL-corrupted release input: {name}")
    if suffix == ".pdf" and not (data.startswith(b"%PDF-") and data.rstrip().endswith(b"%%EOF")):
        raise ValueError(f"Missing PDF header or trailer: {name}")
    return hashlib.sha256(data).hexdigest(), len(data), executable


def scan(root, revision, paths=()):
    """Read the index directly for --staged, otherwise read the specified commit."""
    if revision is None:
        rows = git(root, "ls-files", "--stage", "-z", "--", *paths)
    else:
        if not re.fullmatch(r"[0-9a-f]{40}|[0-9a-f]{64}", revision):
            raise ValueError("Expected a full Git revision")
        if git(root, "rev-parse", "--verify", revision + "^{commit}").decode().strip() != revision:
            raise ValueError("Expected a commit object")
        rows = git(root, "ls-tree", "-rz", revision, "--", *paths)
    entries = []
    for row in rows.split(b"\0"):
        if row:
            meta, path = row.split(b"\t", 1)
            if revision is None:
                mode, oid, stage = meta.split()
                if stage != b"0":
                    raise ValueError("Unresolved index entries")
            else:
                mode, _, oid = meta.split()
            if mode not in (b"100644", b"100755") or b"\n" in path:
                raise ValueError(f"Unsupported Git input: {path!r}")
            entries.append((path.decode(), oid, mode == b"100755"))
    result, failures = {}, []
    for offset in range(0, len(entries), 256):
        batch = entries[offset:offset + 256]
        objects = io.BytesIO(git(root, "cat-file", "--batch", data=b"".join(o + b"\n" for _, o, _ in batch)))
        for name, oid, executable in batch:
            actual, kind, size = objects.readline().split()
            data = objects.read(int(size))
            if actual != oid or kind != b"blob" or objects.read(1) != b"\n":
                raise ValueError("Incomplete Git object stream")
            try:
                result[name] = fingerprint(name, data, executable)
            except ValueError as error:
                failures.append(str(error))
    if failures:
        raise ValueError("\n".join(failures))
    if not result:
        raise ValueError("No tracked files")
    return result


def committed(root, revision):
    result = scan(root, revision, INPUTS)
    # Schema 1 archives predate the aggregate qualification checker and its imports.
    if "scripts/release-qualification.py" not in result:
        for name in ("scripts/evaluate-media.py", "scripts/evaluate-pilot.py"):
            result.pop(name, None)
    if "app/build.gradle.kts" not in result:
        raise ValueError("Missing committed app/build.gradle.kts")
    return result


def manifest(files):
    return "".join(f"{files[name][0]}  {name}\n" for name in sorted(files)).encode()


def snapshot(root, work, output, require_clean=False):
    revision = git(root, "rev-parse", "HEAD").decode().strip()
    # Inspect the entire frozen tree without adding non-Android files to the archive.
    scan(root, revision)
    expected = committed(root, revision)
    files = {}
    names = git(root, "ls-files", "-z", "--cached", "--others", "--exclude-standard", "--", *INPUTS)
    for name in sorted(set(names.decode().split("\0")) - {""}):
        src = root / name
        if src.is_symlink() or "\n" in name or not src.resolve().is_relative_to(root.resolve()):
            raise ValueError("Unexpected source path")
        if not src.exists():
            continue
        dest = work / name
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(src, dest)
        files[name] = fingerprint(name, dest.read_bytes(), bool(dest.stat().st_mode & 0o100))
    # A staged edit can be absent from the working copy (for example after
    # restoring just the working file). Check both views against HEAD.
    modified = files != expected or scan(root, None, INPUTS) != expected
    if require_clean and modified:
        raise ValueError("Release inputs differ from the committed revision")
    output.mkdir(mode=0o700, parents=True, exist_ok=False)
    (output / "inputs.sha256").write_bytes(manifest(files))
    shutil.make_archive(str(output / "source"), "gztar", work)
    return {"revision": revision, "modified_inputs": modified}


def verify(root, folder, revision):
    expected = committed(root, revision)
    if (folder / "inputs.sha256").read_bytes() != manifest(expected):
        raise ValueError("Release input list differs from Git")
    # Read only regular files in memory. Never extract or run the supplied archive.
    with tarfile.open(folder / "source.tar.gz", "r:gz") as archive:
        for item in archive:
            name = item.name.removeprefix("./")
            if item.name.startswith("/") or ".." in Path(name).parts:
                raise ValueError("Unsafe archive path")
            if item.isdir():
                continue
            entry = expected.pop(name, None)
            if (not item.isfile() or entry is None or item.size != entry[1]
                    or bool(item.mode & 0o111) != entry[2]
                    or hashlib.file_digest(archive.extractfile(item), "sha256").hexdigest() != entry[0]):
                raise ValueError("Release archive differs from Git")
    if expected:
        raise ValueError("Missing release source files")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    group = parser.add_mutually_exclusive_group()
    group.add_argument("--staged", action="store_true", help="check the proposed Git index tree")
    group.add_argument("--revision", default="HEAD", help="commit to check (default HEAD)")
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    try:
        revision = None if args.staged else git(
            root, "rev-parse", "--verify", "--end-of-options", args.revision + "^{commit}").decode().strip()
        files = scan(root, revision)
        print(f"Checked {len(files)} tracked files in {revision or 'the Git index'}")
    except (ValueError, OSError, subprocess.CalledProcessError) as error:
        parser.exit(2, f"Source integrity check failed: {error}\n")
