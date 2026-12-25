"""Turn icons of Material Design Icons into Android drawables and the table that names them.

Usage: python3 import_icons.py <folder with the .svg files of the npm package @mdi/svg>

icons.tsv says which icon belongs to which action. Run this again after changing it.
"""

import re
import sys
from pathlib import Path

HERE: Path = Path(__file__).resolve().parent
APP: Path = HERE.parents[1] / "app/src/main"
DRAWABLES: Path = APP / "res/drawable"
TABLE: Path = APP / "kotlin/app/wingpad/ui/ActionIcons.kt"

VECTOR = """<?xml version="1.0" encoding="utf-8"?>
<!-- Material Design Icons "{icon}", Apache License 2.0, see third_party/material-design-icons -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="{path}" />
</vector>
"""


def read_table() -> dict[str, str]:
    """Return the icon for each action."""
    lines = (HERE / "icons.tsv").read_text(encoding="utf-8").splitlines()
    rows = [line.split("\t") for line in lines if line and not line.startswith("#")]
    return {action: icon for action, icon in rows}


def read_path(svg: Path) -> str:
    """Return the only path of an icon."""
    paths = re.findall(r'<path d="([^"]+)"', svg.read_text(encoding="utf-8"))
    if len(paths) != 1:
        raise ValueError(f"{svg.name} has {len(paths)} paths, expected 1")
    return paths[0]


def drawable(icon: str) -> str:
    """Return the resource name of an icon."""
    return "mdi_" + icon.replace("-", "_")


def main() -> int:
    """Write the drawables and the Kotlin table."""
    if len(sys.argv) != 2:
        print(__doc__, file=sys.stderr)
        return 2
    icons = read_table()
    try:
        files = {
            drawable(icon): VECTOR.format(icon=icon, path=read_path(Path(sys.argv[1]) / f"{icon}.svg"))
            for icon in sorted(set(icons.values()))
        }
    except (OSError, ValueError) as error:
        print(f"Cannot read an icon: {error}", file=sys.stderr)
        return 1
    for old in DRAWABLES.glob("mdi_*.xml"):
        old.unlink()
    for name, content in files.items():
        (DRAWABLES / f"{name}.xml").write_text(content, encoding="utf-8")
    rows = "\n".join(f'    "{action}" to R.drawable.{drawable(icon)},' for action, icon in icons.items())
    TABLE.write_text(
        "package app.wingpad.ui\n\n"
        "import androidx.annotation.DrawableRes\n"
        "import app.wingpad.R\n\n"
        "// Written by third_party/material-design-icons/import_icons.py. Change icons.tsv instead.\n\n"
        "/** The icon of an action, or null for one that a later game version has added. */\n"
        "@DrawableRes\n"
        "internal fun actionIcon(action: String): Int? = ICONS[action]\n\n"
        f"private val ICONS: Map<String, Int> = mapOf(\n{rows}\n)\n",
        encoding="utf-8",
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
