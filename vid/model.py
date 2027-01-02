"""Skupna mreža za rastlino in kakovost lista. Zagon storitve ne potrebuje interneta."""
from pathlib import Path

import torch
from torch import nn
from torchvision.models import MobileNet_V3_Large_Weights, mobilenet_v3_large

if __package__:
    from .predobdelava import pripravi_za_model
else:
    from predobdelava import pripravi_za_model

RASTLINE = ("koruza", "krompir", "trta")
KAKOVOSTI = ("zdrava", "blaga", "huda")
ARHITEKTURA = "mobilenet_v3_large"
REZULTATI = Path(__file__).resolve().parent / "rezultati"


class KiberKmet(nn.Module):
    def __init__(self, preducen=False):
        super().__init__()
        utezi = MobileNet_V3_Large_Weights.IMAGENET1K_V2 if preducen else None
        osnova = mobilenet_v3_large(weights=utezi)
        self.telo = osnova.features
        self.povprecje = osnova.avgpool
        # Po povprečenju ostane 960 značilnic. Izpustimo prvotni klasifikator za ImageNet.
        velikost = osnova.classifier[0].in_features
        self.rastlina = nn.Sequential(nn.Dropout(0.2), nn.Linear(velikost, len(RASTLINE)))
        self.kakovost = nn.Sequential(nn.Dropout(0.2), nn.Linear(velikost, len(KAKOVOSTI)))

    def forward(self, slike):
        x = self.povprecje(self.telo(slike)).flatten(1)
        # CrossEntropyLoss pričakuje surove ocene. Softmax potrebujemo pri napovedi.
        return self.rastlina(x), self.kakovost(x)


def nalozi_model(pot=REZULTATI / "model.pt", naprava="cpu"):
    zapis = torch.load(pot, map_location="cpu", weights_only=True)
    if (zapis["arhitektura"] != ARHITEKTURA or tuple(zapis["rastline"]) != RASTLINE
            or tuple(zapis["kakovosti"]) != KAKOVOSTI):
        raise ValueError("Arhitektura ali vrstni red razredov v modelu se ne ujema.")
    model = KiberKmet()
    model.load_state_dict(zapis["utezi"])
    return model.to(naprava).eval()


@torch.inference_mode()
def napovej(model, vir):
    """Sprejme pot, bajte ali odprto datoteko s fotografijo."""
    x = torch.from_numpy(pripravi_za_model(vir)).unsqueeze(0)
    vrsta, stanje = model(x.to(next(model.parameters()).device))

    def izbira(ocene, oznake):
        verjetnost, indeks = ocene[0].softmax(0).max(0)
        return oznake[indeks.item()], verjetnost.item()

    rastlina, p = izbira(vrsta, RASTLINE)
    kakovost, q = izbira(stanje, KAKOVOSTI)
    return {"rastlina": rastlina, "kakovost": kakovost,
            "zanesljivost_rastline": p, "zanesljivost_kakovosti": q}


if __name__ == "__main__":
    import argparse
    import json

    parser = argparse.ArgumentParser(description="Prepoznaj rastlino in oceni kakovost lista.")
    parser.add_argument("slika", type=Path)
    parser.add_argument("--model", type=Path, default=REZULTATI / "model.pt")
    args = parser.parse_args()
    print(json.dumps(napovej(nalozi_model(args.model), args.slika), ensure_ascii=False, indent=2))
