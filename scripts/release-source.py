"""Compare Android release inputs with actual Git objects, independently of the index."""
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
          "scripts/check-release.py", "scripts/release-source.py", "scripts/test-release.py")
TEXT = {".kt", ".kts", ".java", ".gradle", ".properties", ".toml", ".xml", ".json", ".pro",
        ".py", ".sh", ".cpp", ".h", ".c", ".bat", ".md"}


def git(root, *args, data=None):
    return subprocess.check_output(["git", "--no-replace-objects", *args], input=data, cwd=root)


def fingerprint(name, data, executable):
    text = Path(name).suffix in TEXT or name in ("LICENSE", "gradlew")
    if (text and (b"\0" in data or not data.strip())) or (data and not data.strip(b"\0")):
        raise ValueError(f"Empty or NUL-corrupted release input: {name}")
    return hashlib.sha256(data).hexdigest(), len(data), executable


def committed(root, revision):
    if not re.fullmatch(r"[0-9a-f]{40}|[0-9a-f]{64}", revision):
        raise ValueError("Expected a full Git revision")
    if git(root, "rev-parse", "--verify", revision + "^{commit}").decode().strip() != revision:
        raise ValueError("Expected a commit object")
    entries = []
    for row in git(root, "ls-tree", "-rz", revision, "--", *INPUTS).split(b"\0"):
        if row:
            meta, path = row.split(b"\t", 1)
            mode, kind, oid = meta.split()
            if kind != b"blob" or mode not in (b"100644", b"100755") or b"\n" in path:
                raise ValueError("Unsupported Git release input")
            entries.append((path.decode(), oid, mode == b"100755"))
    # One batch also works for staged changes, assume-unchanged files and a damaged HEAD
    # masked by a good working copy. Never rely on git status for byte identity.
    objects = io.BytesIO(git(root, "cat-file", "--batch", data=b"".join(o + b"\n" for _, o, _ in entries)))
    result = {}
    for name, oid, executable in entries:
        actual, kind, size = objects.readline().split()
        data = objects.read(int(size))
        if actual != oid or kind != b"blob" or objects.read(1) != b"\n":
            raise ValueError("Incomplete Git object stream")
        result[name] = fingerprint(name, data, executable)
    if "app/build.gradle.kts" not in result:
        raise ValueError("Missing committed app/build.gradle.kts")
    return result


def manifest(files):
    return "".join(f"{files[name][0]}  {name}\n" for name in sorted(files)).encode()


def snapshot(root, work, output, require_clean=False):
    revision = git(root, "rev-parse", "HEAD").decode().strip()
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
    if require_clean and files != expected:
        raise ValueError("Release inputs differ from the committed revision")
    output.mkdir(mode=0o700, parents=True, exist_ok=False)
    (output / "inputs.sha256").write_bytes(manifest(files))
    shutil.make_archive(str(output / "source"), "gztar", work)
    return {"revision": revision, "modified_inputs": files != expected}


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
