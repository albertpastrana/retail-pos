"""Shared fixture regression checks; also run from CatalogVariantModelTest."""

import csv
import importlib.util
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


if __name__ == "__main__":
    unittest.main()
