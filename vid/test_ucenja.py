"""Kontrolni testi brez prenosa učnih slik in uteži."""
import tempfile
import unittest
from pathlib import Path

import numpy as np
import torch

from model import KiberKmet, nalozi_model
from ucenje import faza, izguba, merila, shrani


class TestUcenja(unittest.TestCase):
    def test_neznana_kakovost(self):
        for oznake in ([-1, -1], [1, -1]):
            ocene = torch.zeros(2, 3, requires_grad=True)
            vsota, masa = izguba(ocene, torch.tensor(oznake), torch.ones(3))
            loss = vsota / masa.clamp_min(1e-8)
            loss.backward()
            self.assertTrue(torch.isfinite(loss))
            self.assertTrue((ocene.grad[-1] == 0).all())
            self.assertEqual(masa.item(), oznake.count(1))

    def test_merila(self):
        pravi = np.array([0, 1, 1, 2, -1])
        napovedi = np.array([0, 1, 0, 2, 0])
        tocnost, f1 = merila(pravi, napovedi, 3)
        self.assertAlmostEqual(tocnost, 3/4)
        self.assertAlmostEqual(f1, (2/3 + 2/3 + 1)/3)

    def test_doucevanje_in_shranjevanje(self):
        torch.manual_seed(42)
        model = KiberKmet()
        opt = torch.optim.AdamW(model.parameters(), lr=0.001)
        scaler = torch.amp.GradScaler("cuda", enabled=False)
        x = torch.randn(4, 3, 64, 64)
        y = torch.tensor([[0, -1], [1, 0], [2, 1], [2, 2]])
        zacetek = model.telo[0][0].weight.detach().clone()
        konec = model.telo[-1][0].weight.detach().clone()
        povprecje = model.telo[-1][1].running_mean.clone()
        glava = model.rastlina[1].weight.detach().clone()
        podatki = [(x, y)]
        utezi = [torch.ones(3), torch.ones(3)]

        faza(model, podatki, utezi, "cpu", opt, scaler, glavi=True)
        self.assertFalse(torch.equal(glava, model.rastlina[1].weight))
        self.assertTrue(torch.equal(konec, model.telo[-1][0].weight))
        self.assertTrue(torch.equal(povprecje, model.telo[-1][1].running_mean))

        faza(model, podatki, utezi, "cpu", opt, scaler)
        self.assertTrue(torch.equal(zacetek, model.telo[0][0].weight))
        self.assertFalse(torch.equal(konec, model.telo[-1][0].weight))
        with tempfile.TemporaryDirectory() as mapa, torch.inference_mode():
            shrani(model, Path(mapa), 2, {})
            kopija = nalozi_model(Path(mapa) / "model.pt")
            self.assertFalse(kopija.training)
            torch.testing.assert_close(kopija(x), model.eval()(x))


if __name__ == "__main__":
    unittest.main()
