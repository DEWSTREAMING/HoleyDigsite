"""Stops an archived script before it writes anything. See README.md in this folder."""
import os
import sys

if os.environ.get("HD_RUN_ARCHIVED") != "1":
    sys.exit("This script is archived (tools/archive/README.md). It is kept for reference and must not be rerun:\n"
             "the files it once wrote now belong to other generators or were changed by hand.\n"
             "Find the current owner of a file with: python tools/owners.py <file>")
