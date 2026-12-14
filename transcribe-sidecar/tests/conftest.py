import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TEST_KEY = "test-key"

# app 은 가져올 때 키를 읽는다. 가져오기 전에 둔다.
os.environ["TRANSCRIBE_API_KEY"] = TEST_KEY
sys.path.insert(0, str(ROOT / "src"))
