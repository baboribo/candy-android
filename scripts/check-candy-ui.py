"""Enforce Candy UI ownership at the Kotlin source boundary.

This is intentionally a narrow policy guard, not a replacement for Compose lint.
"""
from pathlib import Path
import re
import sys

root = Path(__file__).resolve().parents[1]
app = root / "app/src/main/java"
library = root / "designsystem/src/main/java"
raw = ("Button", "FilledTonalButton", "OutlinedButton", "TextButton", "ElevatedButton",
       "IconButton", "FilledIconButton", "FilledTonalIconButton", "OutlinedIconButton",
       "Switch", "Checkbox", "RadioButton", "FilterChip", "AssistChip", "SuggestionChip",
       "InputChip", "ListItem", "DropdownMenu", "DropdownMenuItem", "ModalBottomSheet",
       "AlertDialog", "Snackbar", "Slider", "TextField", "OutlinedTextField", "BasicTextField", "NavigationBarItem", "NavigationRailItem", "Dialog", "Badge", "BadgedBox", "Card", "ElevatedCard", "OutlinedCard",
       "TooltipBox", "PlainTooltip", "RichTooltip", "CircularProgressIndicator", "LinearProgressIndicator",
       "TopAppBar", "LargeTopAppBar")
owned = ("AppButton", "AppOutlineButton", "AppTextButton", "AppIconTarget", "AppIconButton",
         "AppFilledIconButton", "AppTransportPlayButton", "AppChip", "AppSwitch", "AppProgress",
         "AppMenu", "AppMenuItem", "AppDialog", "AppSheet", "AppActionSheet", "AppSheetSurface",
         "AppSheetActionRow", "AppSheetSwitchRow", "AppSheetChoiceRow", "AppSheetMediaHeader",
         "AppRowSurface", "AppListRow", "Playhead", "AppSnackbarHost", "RootTopBar",
         "AppDetailTopBar", "AppShelfHeader", "AppStatusView", "AppLoadingList", "AppTextField", "AppSearchField", "AppNavigationItem", "AppMessageDialog", "AppInputDialog", "AppFullScreenDialog",
         "AppSheetStack", "AppSheetHeading", "AppSheetSelection", "AppSheetForm", "AppAlert", "AppStatus",
         "AppInlineStatus", "AppRetryRow", "AppBadge", "AppIconBadge", "AppCard", "AppTooltip",
         "AppLinearProgress", "AppLargeTopBar", "AmbientBackdrop", "AppValueSlider")
errors = []
def clean(text):
    return re.sub(r'/\*[\s\S]*?\*/|//[^\n]*|"""[\s\S]*?"""|"(?:\\.|[^"\\])*"', lambda m: "\n"*m.group().count("\n"), text)
for file in app.rglob("*.kt"):
    src = clean(file.read_text(encoding="utf-8"))
    raw_names = set(raw)
    for match in re.finditer(r"(?m)^\s*import\s+androidx\.compose\.material3\.([\w]+)\s+as\s+([\w]+)", src):
        if match.group(1) in raw:
            raw_names.add(match.group(2))
    for match in re.finditer(r"(?<![\w])("+"|".join(sorted(raw_names))+r")\s*\(", src):
        errors.append(f"{file.relative_to(root)}:{src.count(chr(10),0,match.start())+1}: use Candy UI instead of {match.group(1)}")
    for match in re.finditer(r"\bfun\s+("+"|".join(owned)+r")\s*\(", src):
        errors.append(f"{file.relative_to(root)}: duplicate library ownership {match.group(1)}")
for file in library.rglob("*.kt"):
    src = clean(file.read_text(encoding="utf-8"))
    if re.search(r"(?m)^\s*import\s+dev\.ema\.musicprototype\.(?:app|domain|data|playback|R)(?:\.|\b)",src):
        errors.append(f"{file.relative_to(root)}: library must not depend on app/business logic")
if not library.exists() or not list(library.rglob("*.kt")):
    errors.append("Missing designsystem sources")
if errors:
    print("\n".join(errors))
    sys.exit(1)
print("Candy UI ownership guard passed")
