"""Import-boundary model interpretation shared with Java's CatalogImportModel.

The optional ninth product TSV field is the explicit model. Eight-field legacy
files use the packaged compatibility profiles; names are never parsing rules in
brand-editing operations. Keep regexes compatible with Java and Python.
"""

import re
from pathlib import Path


def load_profiles():
    path = Path(__file__).resolve().parent.parent / "resources/catalog-reference-profiles.tsv"
    profiles = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        brand, pattern = line.split("\t")
        if brand in profiles:
            raise ValueError("Duplicate catalogue reference profile")
        profiles[brand] = re.compile(pattern)
    return profiles


PROFILES = load_profiles()


def has_explicit_model(row: list[str]) -> bool:
    return len(row) > 8 and bool(row[8].strip())


def matches_model(row: list[str], model: str, normalize) -> bool:
    actual = product_model(row)
    return actual == model.strip() if has_explicit_model(row) else normalize(actual) == normalize(model)


def product_model(row: list[str]) -> str:
    if has_explicit_model(row):
        return row[8].strip()
    reference = row[1].strip()
    profile = PROFILES.get(row[7].strip() if len(row) > 7 else "")
    match = profile.search(reference) if profile else None
    if match:
        return next(value for value in match.groups() if value is not None).strip()
    return reference
