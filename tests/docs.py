"""Validate the two language trees, their local links and GitHub heading anchors."""
import re
from pathlib import Path
from urllib.parse import unquote, urlsplit

root = Path(__file__).resolve().parents[1]
pages = sorted([*root.glob("*.md"), *(root / "docs").glob("*.md")])
errors = []
count = 0
for page in pages:
    source = page.read_text(encoding="utf-8")
    companion = page.name[:-6] + ".md" if page.name.endswith(".en.md") else page.stem + ".en.md"
    if "](" + companion + ")" not in source:
        errors.append(f"{page.name}: missing language link to {companion}")
    for match in re.finditer(r"\]\(([^()\n]+)\)", source):
        url = urlsplit(match[1])
        if url.scheme or url.netloc:
            continue
        count += 1
        dest = page.parent / unquote(url.path) if url.path else page
        if not dest.exists():
            errors.append(f"{page.name}: missing {match[1]}")
        elif url.fragment and dest.suffix == ".md":
            anchors = set()
            for heading in re.findall(r"^#+\s+(.+)$", dest.read_text(encoding="utf-8"), re.M):
                slug = re.sub(r"[^\w -]", "", heading.lower()).replace(" ", "-")
                anchors.add(slug)
            if unquote(url.fragment) not in anchors:
                errors.append(f"{page.name}: missing anchor {match[1]}")
if errors:
    raise SystemExit("\n".join(errors))
print(f"OK: {len(pages) // 2} language pairs, {count} local links")
