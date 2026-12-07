"""Shared fixture regression checks; also run from CatalogVariantModelTest."""

import csv
import importlib.util
import io
from decimal import Decimal
from pathlib import Path
import unittest

from catalog_models import product_model


def load_helper(filename):
    spec = importlib.util.spec_from_file_location(filename, Path(__file__).with_name(filename))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


class CatalogModelsTest(unittest.TestCase):
    def test_java_python_and_pricing_use_the_same_model_fixtures(self):
        pricing = load_helper("apply-model-price.py")
        invoices = load_helper("enrich-prices-from-invoices.py")
        fixtures = Path(__file__).resolve().parent.parent / "src/integrationTest/fixtures/catalog/models.tsv"
        with fixtures.open(encoding="utf-8", newline="") as source:
            for fields in csv.reader(source, delimiter="\t"):
                if fields[0].startswith("#"):
                    continue
                reference, brand, explicit, expected = fields
                row = ["id", reference, "code", "name", "category", "0", "0", brand, explicit]
                for parser in (product_model, pricing.product_model, invoices.product_model):
                    with self.subTest(reference=reference, brand=brand, explicit=explicit):
                        self.assertEqual(expected, parser(row))
        # A renamed brand with an explicit identity selects exactly its variants.
        rows = [
            ["a", "arbitrary-S", "1", "name", "cat", "0", "0", "Renamed", "model"],
            ["b", "different-M", "2", "name", "cat", "0", "0", "Renamed", "model"],
            ["c", "model-other", "3", "name", "cat", "0", "0", "Renamed", "other"],
        ]
        self.assertEqual(rows[:2], pricing.find_variants(rows, "Renamed", "model"))
        self.assertEqual([], pricing.find_variants(rows, "Renamed", "arbitrary"))
        invoice = {"Codi": "2850 032", invoices.DESCRIPTION: "SUJETADOR SELENE"}
        explicit_selene = [
            ["a", "arbitrary-S", "1", "SUJETADOR", "cat", "0", "0", "Selene", "06032"],
            ["b", "different-M", "2", "SUJETADOR", "cat", "0", "0", "Selene", "06032"],
        ]
        self.assertEqual(explicit_selene, invoices.selene_matches(invoice, explicit_selene))

    def test_explicit_models_do_not_collapse_punctuation_case_or_accents(self):
        pricing = load_helper("apply-model-price.py")
        invoices = load_helper("enrich-prices-from-invoices.py")
        for variant in ("M1", "m-1", "Ḿ-1"):
            rows = [
                ["a", "REF-S", "1", "name", "cat", "0", "0", "Avetset", "M-1"],
                ["b", "REF-M", "2", "name", "cat", "0", "0", "Avetset", variant],
            ]
            self.assertEqual(rows[:1], pricing.find_variants(rows, "Avetset", "M-1"))
            invoice = {"Codi": "M-1", invoices.DESCRIPTION: "AVET"}
            self.assertEqual(rows[:1], invoices.find_products(invoice, {"Avetset": rows}))
        # A normalized legacy match must not silently join another explicit family.
        mixed = rows[:1] + [["c", "M1-S", "3", "name", "cat", "0", "0", "Avetset"]]
        with self.assertRaisesRegex(SystemExit, "Ambiguous"):
            pricing.find_variants(mixed, "Avetset", "M-1")
        self.assertEqual([], invoices.find_products(invoice, {"Avetset": mixed}))

    def test_description_fallback_cannot_override_an_explicit_model(self):
        invoices = load_helper("enrich-prices-from-invoices.py")
        rows = [
            ["a", "06032", "1", "SUJETADOR AURORA", "cat", "0", "0", "Selene", "06099"],
            ["b", "other", "2", "SUJETADOR AURORA", "cat", "0", "0", "Selene", "06100"],
        ]
        invoice = {"Codi": "2850 032", invoices.DESCRIPTION: "SUJETADOR SELENE AURORA"}
        self.assertEqual([], invoices.selene_matches(invoice, rows))
        legacy = ["c", "06032", "3", "SUJETADOR AURORA", "cat", "0", "0", "Selene"]
        self.assertEqual([legacy], invoices.selene_matches(invoice, rows + [legacy]))
        invoice["Codi"] = "unknown"
        self.assertEqual([], invoices.selene_matches(invoice, rows))

    def test_insert_batches_quote_fields_and_reject_physical_line_breaks(self):
        pricing = load_helper("apply-model-price.py")
        row = ["a", 'REF"S', "1", 'Name\t"quoted"', "cat", "0", "0", "Brand", "M\t1"]
        output = io.StringIO()
        pricing.write_insert_batch(output, [row], Decimal("1"), Decimal("2"))
        self.assertEqual([row[:5] + ["1.000000", "2.000000", "Brand", "M\t1"]],
                         list(csv.reader(io.StringIO(output.getvalue()), delimiter="\t")))
        for separator in ("\n", "\r"):
            invalid = row.copy()
            invalid[8] = "M" + separator + "1"
            output = io.StringIO()
            with self.assertRaisesRegex(ValueError, "line breaks"):
                pricing.write_insert_batch(output, [invalid], Decimal("1"), Decimal("2"))
            self.assertEqual("", output.getvalue())


if __name__ == "__main__":
    unittest.main()
