#!/usr/bin/env python3
"""Generates browsable HTML Javadoc for BEI's public API packages (com.itmecasey.bei.api.*).

Usage:
    python scripts/build_javadoc.py [--version mc26.4] [--loader neoforge] [--out build/docs/javadoc]
"""
import argparse
import os
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def find_javadoc():
    home = os.environ.get("JAVA_HOME")
    if home:
        found = shutil.which("javadoc", path=str(Path(home) / "bin"))
        if found:
            return found
    found = shutil.which("javadoc")
    if not found:
        sys.exit("javadoc not found; set JAVA_HOME")
    return found


def main():
    parser = argparse.ArgumentParser(description="Build BEI public API Javadoc.")
    parser.add_argument("--version", default="mc26.4", help="Version folder under versions/ (default: mc26.4)")
    parser.add_argument("--loader", default="neoforge", help="Loader folder under versions/<version>/ (default: neoforge)")
    parser.add_argument("--out", default=str(ROOT / "build" / "docs" / "javadoc"), help="Output directory")
    args = parser.parse_args()

    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)

    api_dir = ROOT / "versions" / args.version / args.loader / "src" / "main" / "java" / "com" / "itmecasey" / "bei" / "api"
    sources = sorted(str(p) for p in api_dir.rglob("*.java")) if api_dir.is_dir() else []
    if not sources:
        sys.exit(f"No API source files found in {api_dir}.")

    cmd = [
        find_javadoc(),
        "-d", str(out_dir),
        "-windowtitle", f"BEI API ({args.version} {args.loader})",
        "-doctitle", f"BEI Public API ({args.version} {args.loader})",
        "-Xdoclint:none",
        "--ignore-source-errors",
        "-quiet",
        *sources,
    ]
    print(f"Generating Javadoc for {len(sources)} {args.version}/{args.loader} API files -> {out_dir}")
    res = subprocess.run(cmd, text=True)
    if res.returncode != 0:
        sys.exit(res.returncode)
    print(f"Done: {out_dir / 'index.html'}")


if __name__ == "__main__":
    main()
