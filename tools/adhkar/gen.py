import json,sys
import os; sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
import glob, importlib.util
from tr import T, M as MER
t=json.load(open(sys.argv[1])); out=sys.argv[2]
# (id, fois) : liste de l'appli Adhkar (+ ajouts validés), répétitions de l'appli Adhkar ; ordre choisi par le parent le 2026-12-20
# (matin donné, soir calqué dessus, nuit : invocations, versets, puis « أسلمت نفسي » en dernier)
M=[(15,3),(22,3),(16,3),(7,1),(13,1),(10,3),(17,1),(12,7),(6,1),(14,1),(19,1),(5,1),(8,1),(9,1),(11,3),(23,1),(2,3),(3,3),(4,3),(94,100),(20,100)]
E=[(41,3),(42,3),(32,1),(39,1),(35,3),(43,1),(37,7),(31,1),(40,1),(45,1),(30,1),(33,1),(34,1),(36,3),(38,1),(27,3),(28,3),(29,3),(47,100),(46,100)]
N=[(54,1),(55,1),(56,1),(61,1),(63,1),(57,1),(52,1),(53,1),(65,1)]
# numéros de versets : id -> premier verset ; l'arabe reçoit ﴿n﴾ (chiffres arabes) après chaque verset
AYA={2:1,27:1,3:1,28:1,4:1,29:1,52:255,53:285}
AR_DIGITS=str.maketrans("0123456789","٠١٢٣٤٥٦٧٨٩")
def numbered(i, txt):
    if i not in AYA: return txt
    head, sep, body = txt.rpartition("\n")
    parts=[p.strip() for p in body.split("۝")]
    body=" ".join(f"{p} ﴿{str(AYA[i]+k).translate(AR_DIGITS)}﴾" for k,p in enumerate(parts))
    return head+sep+body

# autres langues : i18n/<code>.py (dict T), traduites de l'anglais ;
# clé = « t » (traduction) ou « m » (bienfait) + premier id portant ce texte anglais
LANGS={}
for f in sorted(glob.glob(os.path.join(os.path.dirname(os.path.abspath(__file__)),"i18n","*.py"))):
    code=os.path.basename(f)[:-3]
    spec=importlib.util.spec_from_file_location("i18n_"+code, f); mod=importlib.util.module_from_spec(spec); spec.loader.exec_module(mod)
    LANGS[code]=mod.T
TKEY={}; first={}
for k,v in T.items(): TKEY[k]="t%d"%first.setdefault(v[1],k)
MKEY={}; first={}
for k,v in MER.items():
    if v[1]: MKEY[k]="m%d"%first.setdefault(v[1],k)
keys=set(TKEY.values())|set(MKEY.values())
for l,d in LANGS.items():
    miss=sorted(keys-set(d)); extra=sorted(set(d)-keys)
    if miss: print(f"{l} : traductions manquantes {miss}")
    if extra: print(f"{l} : clés inconnues {extra}")

Q='"""'
def kmap(pairs):
    return "mapOf(" + ", ".join(f'"{l}" to {Q}{x}{Q}' for l,x in pairs if x) + ")"

def lst(name,L):
    s=f"    val {name} = listOf(\n"
    for i,n in L:
        fr,en,ref=T[i]
        mfr,men=MER.get(i,("",""))
        tr=[("fr",fr),("en",en)]+[(l,d.get(TKEY[i],"")) for l,d in LANGS.items()]
        me=[("fr",mfr),("en",men)]+([(l,d.get(MKEY[i],"")) for l,d in LANGS.items()] if i in MKEY else [])
        s+=(f"        Dhikr(\n            {i}, {Q}{numbered(i, t[str(i)].strip())}{Q}, {n}, ref = \"{ref}\",\n"
            f"            tr = {kmap(tr)},\n            merit = {kmap(me)},\n        ),\n")
    return s+"    )\n"
k='''package com.ihsenapps.mawquti.data

// Fichier généré par tools/adhkar/gen.py : ne pas modifier à la main.
// Texte arabe des adhkar (Ḥiṣn al-Muslim). Liste validée le 2026-12-20.

/**
 * Un dhikr : texte arabe (une ligne « بسم الله… » en tête pour les sourates), nombre de répétitions,
 * référence (sourate, recueils de hadiths), traduction et bienfait par langue (code ISO) :
 * français et anglais rédigés pour Mawqūtī, les autres langues traduites de l'anglais.
 */
class Dhikr(
    /** Identifiant stable (sert à garder les compteurs quand l'ordre change). */
    val id: Int,
    val text: String, val times: Int, val ref: String,
    private val tr: Map<String, String>,
    /** Bienfait rapporté dans le hadith (vide s'il n'y en a pas). */
    private val merit: Map<String, String> = emptyMap(),
) {
    /** Traduction dans cette langue, sinon en anglais. */
    fun translation(lang: String): String = tr[lang] ?: tr.getValue("en")
    fun merit(lang: String): String = merit[lang] ?: merit["en"] ?: ""
}

object AdhkarText {
    fun of(slot: Slot): List<Dhikr> = when (slot) {
        Slot.Morning -> morning
        Slot.Evening -> evening
        Slot.Night -> night
    }

'''+lst("morning",M)+"\n"+lst("evening",E)+"\n"+lst("night",N)+"}\n"
open(out,"w").write(k); print(len(M),len(E),len(N), "langues :", ", ".join(["fr","en"]+list(LANGS)))
