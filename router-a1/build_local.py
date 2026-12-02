#!/usr/bin/env python3
"""Run the pinned A1 workflow shell steps on a prepared Ubuntu 22.04 host."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

import yaml


def run_steps(workflow, job, names, workspace, env):
    spec = yaml.safe_load(workflow.read_text())
    steps = spec["jobs"][job]["steps"]
    scripts = {step["name"]: step for step in steps if "name" in step and "run" in step}
    for name in names:
        step = scripts[name]
        print(f"== {name} ==", flush=True)
        subprocess.run(["bash", "-e", "-o", "pipefail", "-c", step["run"]],
                       cwd=workspace / step.get("working-directory", "."), env=env, check=True)
        # The pinned toolchain step is the only one that returns environment variables.
        for line in Path(env["GITHUB_ENV"]).read_text().splitlines():
            key, value = line.split("=", 1)
            if key not in {"MIPS_PREFIX", "STAGING_DIR"}:
                raise ValueError(f"unexpected build environment key {key}")
            env[key] = value


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("workspace", type=Path, help="empty build directory")
    parser.add_argument("--preflight", action="store_true", help="check the host and recipe without downloads")
    parser.add_argument("--personal-batch", type=Path, help="private profile batch outside the repository")
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    personal = args.personal_batch.resolve(strict=True) if args.personal_batch else None
    if personal is not None:
        if os.environ.get("GITHUB_ACTIONS") == "true":
            parser.error("personal images must be built outside GitHub Actions")
        if not personal.is_file() or personal.is_relative_to(root):
            parser.error("personal batch must be a file outside the repository")
        if personal.stat().st_mode & 0o077:
            parser.error("personal batch must not be readable by group or others")
        os.umask(0o077)
    requirements = ("bash", "git", "make", "gcc", "autoconf", "automake", "bison", "flex", "gperf",
                    "cmake", "gawk", "fakeroot", "cpio", "help2man", "makeinfo", "node", "go", "zstd", "curl",
                    "qemu-mipsel", "readelf", "unsquashfs", "sudo")
    missing = [command for command in requirements if shutil.which(command) is None]
    if missing:
        parser.exit(2, "Missing host build tools: " + ", ".join(missing) + "\n")
    if "go1.27.3 " not in subprocess.check_output(["go", "version"], text=True):
        parser.exit(2, "The client recipe requires Go 1.27.3\n")
    if args.preflight:
        return
    workspace = args.workspace.resolve()
    if personal is not None and workspace.is_relative_to(root):
        parser.error("private workspace must be outside the repository")
    workspace.mkdir(parents=True, exist_ok=True)
    if personal is not None and workspace.stat().st_mode & 0o077:
        parser.error("private workspace must have mode 0700")
    if any(workspace.iterdir()):
        parser.exit(2, "Use a separate empty build directory\n")
    workflows = root / ".github/workflows"
    shutil.copytree(root / "router-a1", workspace / "router-a1", ignore=shutil.ignore_patterns("__pycache__"))
    refs = (
        ("OpenPadavan/padavan", "83cf647cfe375b3b8bf5395dbeb871e2dc1b245a", "padavan"),
        ("socketboi/lite-client", "9c51d11cdc9683a99d778d1b9c46830123782ea4", "lite"),
    )
    for source, commit, name in refs:
        location = workspace / name
        location.mkdir()
        subprocess.run(["git", "init", "-q"], cwd=location, check=True)
        subprocess.run(["git", "fetch", "--depth=1", f"https://github.com/{source}.git", commit],
                       cwd=location, check=True)
        subprocess.run(["git", "checkout", "--detach", "FETCH_HEAD"], cwd=location, check=True)
    with tempfile.NamedTemporaryFile() as variables:
        env = os.environ | {"GITHUB_ENV": variables.name}
        env.pop("A1_PERSONAL_BATCH", None)
        if personal is not None:
            env["A1_PERSONAL_BATCH"] = str(personal)
        run_steps(workflows / "router-a1-vless-build.yml", "client", (
            "Test and adapt random source for Linux 3.4", "Download pinned MIPS toolchain",
            "Fetch pinned REALITY dependencies", "Cross-compile static REALITY client",
        ), workspace, env)
        (workspace / "candidate").rename(workspace / "client")
        run_steps(workflows / "router-a1-integrated.yml", "build", (
            "Dependencies", "Build upstream toolchain", "Configure exact A1 profile",
            "Apply exact A1 integration", "Compile", "Validate candidate",
        ), workspace, env)
    if personal is not None:
        print("Private image and workspace contain VPN credentials: do not publish or share them.")
    print("Validated files are local. Device installation and recovery still require hardware approval.")


if __name__ == "__main__":
    main()
