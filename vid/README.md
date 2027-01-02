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

## Doučitev modela

Ukaze izvajamo iz mape `vid` v okolju s PyTorch in Torchvision. Odvisnosti za model,
učenje in izris so v `requirements.txt`.

### Uporaba naučenega modela

Za posamezno fotografijo zadoščajo koda v tej mapi, knjižnice in
[shranjene uteži](rezultati/model.pt). Fotografija naj prikazuje list koruze, krompirja ali trte.

```bash
python -m pip install -r requirements.txt
python model.py pot/do/lista.jpg
```

V storitvi model naložimo enkrat ob zagonu. Funkcija `napovej` sprejme tudi bajte JPEG.

```python
from model import nalozi_model, napovej

model = nalozi_model()
rezultat = napovej(model, bajti_fotografije)
```

Rezultat vsebuje `rastlina`, `kakovost`, `zanesljivost_rastline` in `zanesljivost_kakovosti`.
Vsaka zanesljivost je največja vrednost softmax pripadajoče glave. Model vedno izbere
enega od treh razredov, tudi pri fotografiji druge rastline. Iz teh vrednosti ni mogoče
zanesljivo določiti bolezni ali zavrniti neznane vrste.

### Izbira arhitekture

Izbrali smo MobileNetV3 Large z začetnimi utežmi ImageNet-1K V2. Globinske konvolucije
zmanjšajo količino računanja. Eno skupno telo omogoča, da iz vsake slike samo enkrat
izračunamo značilnice za obe nalogi. Vhod ima tri kanale in velikost 224 × 224.
Po prostorskem povprečenju podamo 960 značilnic dvema ločenima glavama s `Dropout(0.2)`
in linearnim slojem.

| Izhod | Razredi v vrstnem redu indeksov 0, 1, 2 |
| --- | --- |
| Vrsta rastline | koruza, krompir, trta |
| Kakovost | zdrava, blaga, huda |

### Ponovitev učenja

Uporabimo obstoječi `podatki/mnozice.csv`. Za učenje in validacijo potrebujemo le
PlantVillage in obe zbirki CD&S. Če so slike že na voljo, prvo vrstico preskočimo.

```bash
python podatki/prenesi_zbirke.py plantvillage cds-resnost cds-original
python ucenje.py
```

Če je slika že v `slike_256`, jo učenje prebere od tam. Sicer uporabi izvirnik
in ga pomanjša v pomnilniku. Pri prvem učenju Torchvision prenese začetne uteži,
če jih še ni v predpomnilniku. Za napoved s shranjenim modelom povezave ne potrebujemo.

Privzeto opravimo 10 epoh v paketih po 64 slik. Seme za mešanje in augmentacijo
je 42. Na grafični kartici CUDA računamo z mešano natančnostjo, na CPU s float32.
V prvi epohi posodobimo samo glavi. Nato doučimo še bloke telesa od indeksa 7 naprej.
Pri zamrznjenih blokih ohranimo tudi statistike BatchNorm. AdamW začne s stopnjo
učenja 0,002 za glavi in 0,0002 za telo, nato jo po kosinusni krivulji znižujemo.

Seštejemo uteženi križni entropiji. Utež razreda je kvadratni koren razmerja med
povprečnim številom primerov na razred in številom primerov tega razreda v učni množici.
Od 8.581 učnih slik jih ima 7.834 oznako kakovosti. Ostale prispevajo samo k učenju vrste.
Na validaciji merimo vrsto na 1.810 slikah in kakovost na 1.657 slikah z znano oceno.
Pri obeh izhodih ima vsak razred pri izračunu makro F1 enako težo. Shranimo epoho
z najvišjim povprečjem obeh validacijskih makro F1. Testne slike pri tej izbiri ne sodelujejo.

Če `rezultati` že vsebuje model, se naslednji zagon shrani v novo mapo pod `poskusi`.
Za kratek preizkus na PlantVillage in ponoven izris iz meritev lahko uporabimo

```bash
python ucenje.py --zbirka plantvillage --epohe 2 --izhod poskusi/kratek
python diagrami.py poskusi/kratek
python -m unittest -v test_ucenja
```

### Diagrami učenja

Iz [meritev po epohah](rezultati/ucenje.csv) lahko z `python diagrami.py` ponovno
izrišemo grafe. Črtkana črta označuje shranjeno epoho, oranžne številke ob naslovih
pa njene validacijske meritve. Učne slike se naključno spreminjajo, validacijske so
pri vseh epohah enake.

![Izguba, točnost obeh izhodov in makro F1 za kakovost](rezultati/diagrami.png)

### Rezultati shranjenega modela

Najvišjo povprečno validacijsko oceno je dosegla 10. epoha. Po izbiri smo ponovno
naložili uteži in preverili model na ločeni množici `testna` iz PlantVillage in CD&S.

| Meritev | Validacija | Test |
| --- | ---: | ---: |
| Točnost prepoznave rastline | 99,94 % (1.809/1.810) | 100,00 % (1.787/1.787) |
| Točnost ocene kakovosti | 91,25 % (1.512/1.657) | 91,52 % (1.501/1.640) |
| Makro F1 za kakovost | 0,930 | 0,933 |

Pri 147 testnih slikah manjka oznaka kakovosti, zato smo pri njih preverili samo vrsto.
Pri vseh 139 napakah kakovosti je model zamenjal sosednji stopnji. Za 71 blago
poškodovanih listov je napovedal hudo poškodbo, za 68 hudo poškodovanih pa blago.

Oznake kakovosti PlantVillage temeljijo na samodejni oceni deleža poškodb.
Pri CD&S izhajajo iz lestvice resnosti. Rezultati merijo ujemanje s temi oznakami.
Za oceno delovanja na telefonu potrebujemo še preizkus na lastnih fotografijah.
