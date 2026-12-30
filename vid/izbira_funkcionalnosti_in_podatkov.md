# Kiberkmet – izbira funkcionalnosti in podatkov

Kiberkmet bo s fotografije, posnete s telefonom na parceli, prepoznal vrsto rastline (npr. koruzo) in ocenil njeno kakovost, rezultat pa shranil k parceli.

## Funkcionalnost

Kmet na strani parcele v spletni aplikaciji fotografira rastlino oziroma list. Spletna storitev z modelom strojnega učenja vrne dve stvari: vrsto rastline in oceno njene kakovosti (zdravja), skupaj z zanesljivostjo in priporočilom. Rezultat se shrani v bazo in prikaže na nadzorni plošči, zemljevidu in v igri.

Začetni obseg: 3 rastline (koruza, krompir, vinska trta) in 3 stopnje kakovosti (zdrava, blaga okužba, huda okužba). Kasneje lahko dodamo več rastlin ali natančnejšo oceno s segmentacijo poškodovanega dela lista.

Metoda: predučena konvolucijska mreža (npr. MobileNetV3 ali EfficientNet-B0), dodatno naučena na zbirkah spodaj, z dvema izhodoma: vrsta rastline in stopnja kakovosti.

## Strukturirane informacije

| Podatek | Primer |
| --- | --- |
| Vrsta rastline | koruza |
| Stopnja kakovosti | blaga okužba |
| Ocena kakovosti (1–5) | 3 |
| Verjetna bolezen | koruzna rja |
| Zanesljivost | 0,91 |
| Parcela | Njiva 1 (iz GPS lokacije fotografije) |
| Čas zajema | 5. 1. 2027, 10:42 |
| Priporočilo | pregled in zaščita v naslednjih 7 dneh |

## Nestrukturirani podatki in zajem

- **Fotografije rastlin in listov** (JPEG), zajete s kamero telefona prek spletne aplikacije (gumb »Fotografiraj rastlino« na strani parcele).
- **Lokacija in čas** iz brskalnika ali podatkov EXIF, za samodejno povezavo fotografije s parcelo.

## Drugi viri podatkov

| Vir | Vsebina (približno) | Uporaba |
| --- | --- | --- |
| PlantVillage | ~54.000 slik listov, 38 razredov, 14 rastlin; koruza: zdrava, rja, listna pegavost, siva pegavost | prepoznava rastline in bolezni |
| CD&S (Corn Disease and Severity) | 4.455 slik koruznih listov s polja (2.112 izvirnih), 3 bolezni; 1.077 slik ene bolezni z oceno resnosti 1–5 | učenje ocene kakovosti pri koruzi |
| PlantDoc | ~2.600 slik iz narave, 27 razredov | test v realnih pogojih |
| Slike s terena (3 zbirke, Mendeley Data) | 300 slik koruze, krompirja in trte, polovica zdravih | zunanji preizkus na slikah drugih avtorjev |
| Lastni posnetki | ~100 fotografij koruze, krompirja in trte s polj in vrtov | končni praktični preizkus |

Rastline so izbrane tako, da se ujemajo s pridelki, ki jih Kiberkmet že priporoča (podatki SURS). Zbirka CD&S je prosto dostopna na OSF (osf.io/s6ru5); oceno resnosti ima samo za eno bolezen, zato bomo ostale stopnje kakovosti označili sami.

## Integracija v končno rešitev

1. Frontend (React) pošlje fotografijo in ID parcele na backend.
2. Backend (Node.js) jo posreduje Python spletni storitvi z modelom (zgrajeni na podlagi primera s predmeta).
3. Storitev vrne vrsto rastline, stopnjo in oceno kakovosti, zanesljivost in priporočilo.
4. Backend rezultat zapiše v PostgreSQL (nova tabela, povezana s tabelo Parcela) in ga vrne napravi.
5. Rezultat se prikaže na nadzorni plošči parcele, na zemljevidu in v igri (njiva obarvana po kakovosti).

## Metrike kvalitete

| Metrika | Predlagani cilj |
| --- | --- |
| Točnost prepoznave rastline | ≥ 95 % |
| Točnost stopnje kakovosti (3 razredi) | ≥ 85 % |
| Makro F1 za stopnjo kakovosti | ≥ 0,80 |
| Točnost na lastnih posnetkih | ≥ 70 % |
| Čas odziva storitve na fotografijo | < 2 s |

Za vsak razred pripravimo še natančnost, priklic in matriko zmede. Pri kakovosti nas posebej zanima, ali model zamenjuje sosednje stopnje (blaga in huda okužba) ali tudi zdravo s hudo okuženo rastlino.

## Viri

- [CD&S Dataset (arXiv:2110.12084)](https://arxiv.org/abs/2110.12084v1)
- [CD&S na OSF](https://osf.io/s6ru5)
- [Maize Imagery Dataset – Tanzania](https://data.mendeley.com/datasets/fkw49mz3xs) (CC BY 4.0)
- [Potato Leaf Disease Dataset in Uncontrolled Environment](https://data.mendeley.com/datasets/ptz377bwb8) (CC BY 4.0)
- [ESCA-dataset](https://data.mendeley.com/datasets/89cnxc58kj) (CC BY 4.0)
