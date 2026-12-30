# Javne zbirke slik

Za prepoznavo rastline in oceno njene kakovosti uporabljamo tri javne zbirke, omejene na koruzo, krompir in vinsko trto. Za zunanji preizkus dodamo še [slike s terena](#slike-s-terena) iz treh drugih zbirk. Slike niso v Gitu: vsak jih prenese s skripto `prenesi_zbirke.py`.

## Izbrane zbirke

Številke so preštete iz repozitorijev oziroma OSF (december 2026).

| Zbirka | Kaj vzamemo | Slik | Velikost | Uporaba |
| --- | --- | --- | --- | --- |
| [PlantVillage](https://github.com/spMohanty/PlantVillage-Dataset) | 11 razredov koruze, krompirja in trte (`raw/color`) | 10.066 | ~160 MB | učenje: rastlina + bolezen |
| [PlantDoc](https://github.com/pratikkayal/PlantDoc-Dataset) | 7 razredov istih rastlin, `train` in `test` | 731 | ~260 MB | test v realnih pogojih |
| [CD&S – Dataset_Severity](https://osf.io/s6ru5) | koruza, ocena resnosti 1–5 | 1.077 | ~2,4 GB | učenje ocene kakovosti |
| [CD&S – Dataset_Original](https://osf.io/s6ru5) | koruza s polja, 3 bolezni (`train`, `test`) | 1.571 | ~3,5 GB | dodatno učenje v realnih pogojih |

Zakaj te: PlantVillage ima veliko enotnih slik vseh treh rastlin, PlantDoc slike iz narave z drugačnim ozadjem, CD&S pa je edina najdena javna zbirka z oceno resnosti okužbe.

Licenca: PlantDoc je CC BY 4.0. PlantVillage je odprto dostopna zbirka brez licence v repozitoriju, CD&S na OSF nima navedene licence; obe uporabljamo samo za študijske namene in navajamo vir.

### Slike s terena

Zunanja testna množica `test_teren`: 300 slik iz zbirk, ki jih pri učenju **ne** uporabljamo. Pove, ali model deluje tudi na slikah drugih avtorjev, naprav in krajev.

| Rastlina | Zbirka | Zdravih | Bolnih |
| --- | --- | --- | --- |
| Koruza | [Maize Imagery Dataset – Tanzania](https://data.mendeley.com/datasets/fkw49mz3xs) | 50 | virusna nekroza (MLN) 25, virusna črtavost (MSV) 25 |
| Krompir | [Potato Leaf Disease Dataset in Uncontrolled Environment](https://data.mendeley.com/datasets/ptz377bwb8) (Indonezija) | 50 | bakterijska 9, glivična 9, ogorčice 8, škodljivci 8, krompirjeva plesen 8, virusna 8 |
| Vinska trta | [ESCA-dataset](https://data.mendeley.com/datasets/89cnxc58kj) (Italija) | 50 | esca 50 |

Vse tri so CC BY 4.0, zato v poročilu navedemo avtorje. Izbor slik je naključen, a vsakič enak. Iz arhivov za koruzo (7,5 GB) skripta prebere samo izbrane slike.

- **To niso lastni posnetki.** V poročilu jih imenujemo zunanja testna množica; lastne fotografije ostanejo ločene v `test_lastni`.
- Bolni listi nimajo stopnje *blaga* ali *huda*, zato merimo prepoznavo rastline in ločevanje zdravih listov od bolnih.
- Večine teh bolezni ni v učni množici. Naziva bolezni na njih ne ocenjujemo.
- Zdrava trta večinoma kaže celo krošnjo, ne enega lista, nekaj listov pa je jesensko rumenih. Pri krompirju so nekateri posnetki med seboj zelo podobni.

### Razredi

| Rastlina | PlantVillage | PlantDoc | CD&S |
| --- | --- | --- | --- |
| Koruza | zdrava 1.162, rja 1.192, severni listni ožig 985, siva listna pegavost 513 | rja 116, listni ožig 192, siva listna pegavost 68 | severni listni ožig, siva listna pegavost, severna listna pegavost; resnost 1–5 (108, 330, 297, 231, 111) |
| Krompir | zdrav 152, zgodnja plesen 1.000, krompirjeva plesen 1.000 | zgodnja plesen 117, krompirjeva plesen 105 | – |
| Vinska trta | zdrava 423, črna gniloba 1.180, esca 1.383, listna pegavost 1.076 | zdrava 69, črna gniloba 64 | – |

Neuravnoteženost: zdrav krompir (152) in zdrava trta (423) imata malo slik, zato bomo pri učenju uporabili utež razredov ali dodatno povečevanje podatkov (augmentation).

## Prenos

Potrebna sta Python 3.8+ in git. Iz mape `vid/podatki`:

```
python prenesi_zbirke.py                  # PlantVillage + PlantDoc, ~420 MB
python prenesi_zbirke.py cds-resnost      # CD&S z oceno resnosti, ~2,4 GB
python prenesi_zbirke.py teren            # 300 slik s terena, ~155 MB
python prenesi_zbirke.py vse              # vse, ~6,7 GB
```

PlantVillage se prenese z delnim klonom (samo potrebne mape, brez zgodovine), CD&S kot zip z OSF. PlantDoc se prenaša sliko za sliko, ker ima 25 imen z znaki, ki jih Windows ne dovoli (npr. `slika.jpeg?itok=x.jpg`); ti znaki se zamenjajo z `_`, predolga ali podvojena imena pa dobijo kratek hash. Že prenesena zbirka se preskoči.

## Učna, validacijska in testna množica

```
python pripravi_mnozice.py
```

Potrebuje vse štiri zbirke, slike s terena in `poskodbe.csv` (je v Gitu, glej [Stopnja kakovosti](#stopnja-kakovosti)). Zapiše `mnozice.csv`, ki za vsako sliko pove množico, rastlino, bolezen in kakovost. Slik ne premika. Razdelitev je ob istih slikah vedno enaka.

| Množica | Slik | Vsebina | Namen |
| --- | --- | --- | --- |
| `ucna` | 8.581 | PlantVillage + CD&S, 70 % | učenje |
| `validacijska` | 1.810 | PlantVillage + CD&S, 15 % | izbira nastavitev in najboljše epohe |
| `testna` | 1.787 | PlantVillage + CD&S, 15 % | končna meritev |
| `test_plantdoc` | 715 | ves PlantDoc | meritev na slikah iz narave |
| `test_teren` | 300 | koruza, krompir in trta, po 50 zdravih in 50 bolnih | zunanji preizkus |
| `test_lastni` | – | lastne fotografije v `slike/lastne/<rastlina>/<kakovost>/` | končni preizkus |

Kako preprečimo, da bi bila ista rastlina v učni in testni množici:

- **Dvojniki:** odstranjenih je 532 enakih datotek. Večina je iz CD&S, kjer so iste slike v `original` in `resnost`, zato njihove razdelitve train/test ne uporabljamo.
- **Nasprotujoče si oznake:** odstranjenih je 20 slik, ki se pojavijo pod dvema boleznima ali ocenama resnosti.
- **Isti list:** PlantVillage ima več fotografij istega lista. Vse gredo v isto množico, po seznamu avtorjev `leaf-map.json`. Za koruzo in zdravo trto seznama ni, pri CD&S prav tako ne; tam gredo skupaj slike z zaporednimi številkami (po 10). To puščanje podatkov zmanjša, ne izključi pa ga povsem.

### Stopnja kakovosti

| Slike | Kako dobijo oznako |
| --- | --- |
| zdravi listi | *zdrava* |
| CD&S z oceno resnosti | 1–2 *blaga*, 3–5 *huda* (`KAKOVOST_IZ_RESNOSTI`) |
| bolni listi PlantVillage | poškodovanega manj kot 10 % lista *blaga*, sicer *huda* (`MEJA_HUDA`) |
| lastne fotografije | po mapi, v katero jih damo |

Delež poškodb pri PlantVillage oceni `ocena_poskodb.py`: list vzame iz slike z odstranjenim ozadjem, za poškodovane šteje rjave, sive, rdečkaste in skoraj črne točke. Rezultat je v `poskodbe.csv`. Za spremembo meje zadošča ponovni zagon `pripravi_mnozice.py`; ponovna ocena ni potrebna. Če jo vseeno želimo:

```
pip install -r requirements.txt
python prenesi_zbirke.py plantvillage-maske    # ~93 MB
python ocena_poskodb.py
```

| Učna množica | zdrava | blaga | huda | brez oznake |
| --- | --- | --- | --- | --- |
| koruza | 815 | 863 | 1.790 | 741 |
| krompir | 108 | 549 | 859 | 0 |
| trta | 297 | 1.772 | 781 | 6 |

Omejitve:

- Oznake PlantVillage so **samodejne in približne**, ne ocena strokovnjaka. Na oko je bil pregledan le vzorec 80 slik, zato naj skupina preveri še svojega. Blizu meje (8–12 %, 1.281 slik) so nezanesljive, pri koruzi včasih štejejo svetlo srednjo žilo. V poročilu to navedemo.
- Meji pri CD&S in PlantVillage sta določeni različno, zato *blaga* v obeh zbirkah ne pomeni povsem istega.
- Brez oznake so CD&S `original` in bolni listi PlantDoc. Za meritev kakovosti v naravi je treba bolne liste PlantDoc (646 slik) označiti ročno.
- V učni množici ni zdrave koruze s polja, zato se model lahko delno zanaša na ozadje. Rezultat preverimo na `test_teren` in lastnih fotografijah.
## Struktura po prenosu

```
slike/
  plantvillage/<razred>/*.JPG
  plantdoc/train/<razred>/*.jpg
  plantdoc/test/<razred>/*.jpg
  cds/resnost/...
  cds/original/...
  teren/<rastlina>/<razred>/*.jpg
```
