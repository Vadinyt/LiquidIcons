"""Keep the offline license reader identical to the distributed text notices."""
import shutil
from pathlib import Path
root = Path(__file__).resolve().parents[1]
output = root / "app/src/main/assets/licenses"
output.mkdir(parents=True, exist_ok=True)
for path in sorted((root / "licenses").glob("*")):
    if path.suffix in (".txt", ".md"):
        shutil.copyfile(path, output / path.name)
shutil.copyfile(root / "LICENSE", output / "LiquidIcons-GPL-3.0.txt")
shutil.copyfile(root / "THIRD_PARTY_NOTICES.md", output / "THIRD_PARTY_NOTICES.md")
