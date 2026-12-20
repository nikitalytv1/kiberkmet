# Javne zbirke slik

Za prepoznavo rastline in oceno njene kakovosti uporabljamo tri javne zbirke, omejene na koruzo, krompir in vinsko trto. Slike niso v Gitu: vsak jih prenese s skripto `prenesi_zbirke.py`.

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
python prenesi_zbirke.py vse              # vse štiri, ~6,4 GB
```

PlantVillage se prenese z delnim klonom (samo potrebne mape, brez zgodovine), CD&S kot zip z OSF. PlantDoc se prenaša sliko za sliko, ker ima 25 imen z znaki, ki jih Windows ne dovoli (npr. `slika.jpeg?itok=x.jpg`); ti znaki se zamenjajo z `_`, predolga ali podvojena imena pa dobijo kratek hash. Že prenesena zbirka se preskoči.

## Struktura po prenosu

```
slike/
  plantvillage/<razred>/*.JPG
  plantdoc/train/<razred>/*.jpg
  plantdoc/test/<razred>/*.jpg
  cds/resnost/...
  cds/original/...
```
