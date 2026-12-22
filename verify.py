"""Verify FX131 from the repository root. Use verify-r14.py for the legacy tree."""
from pathlib import Path
import runpy

if __name__ == "__main__":
    runpy.run_path(str(Path(__file__).resolve().parent / "FX131/verify.py"), run_name="__main__")
