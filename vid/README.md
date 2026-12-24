# Računalniški vid

Prepoznava rastline (koruza, krompir, trta) in ocena kakovosti (zdrava, blaga, huda) s fotografije. Zbirke, množice in oznake so opisane v [podatki/README.md](podatki/README.md).

## Predobdelava slik

`predobdelava.py` uporabljata učenje in spletna storitev, da model v aplikaciji dobi enako pripravljene slike kot pri učenju.

| Korak | Učenje | Validacija, test, storitev |
| --- | --- | --- |
| zasuk po EXIF, pretvorba v RGB | da | da |
| krajša stranica na 256 točk | da | da |
| izrez 224 × 224 | naključen | sredinski |
| zrcaljenje, zasuk za 90°, svetlost, kontrast, nasičenost, neostrina | naključno | ne |
| normalizacija ImageNet, oblika (3, 224, 224) | da | da |

Odtenka barv ne spreminjamo in ne režemo premočno, ker barva in delež poškodb določata bolezen in kakovost.

Pred učenjem slike enkrat pomanjšamo v `podatki/slike_256/` (~260 MB, ni v Gitu), da se velike fotografije ne berejo v vsaki epohi:

```
pip install -r podatki/requirements.txt
python predobdelava.py
```

Uporaba v kodi:

```python
from predobdelava import nalozi, pot_256, pripravi_za_model, pripravi_za_ucenje

x = pripravi_za_model(bajti_fotografije)                    # spletna storitev
x = pripravi_za_model(pot_256(vrstica["pot"]))              # validacija in test
x = pripravi_za_ucenje(nalozi(pot_256(vrstica["pot"])), rnd)  # učenje, rnd = random.Random(seme)
```
