"""Convertit le texte du Muṣḥaf de Médine (rasm ʿuthmānī, lecture Ḥafṣ, Complexe du Roi Fahd)
en écriture arabe courante (imlāʾī), vocalisée.

Usage : python3 -I simple.py <dossier des sourates 001.txt…114.txt> <sortie sourate|verset|texte>

Entrée : un fichier par sourate, un verset par ligne, terminé par « ۝ » et son numéro.
Les règles sont volontairement explicites. Les versets utilisés par l'appli (du'as, adhkar)
ont été vérifiés mot à mot ; ailleurs quelques mots rares restent en graphie du muṣḥaf
(ex. الْأَانَ, رَآ, مِئَة) : vérifier tout nouveau verset avant de l'utiliser.
"""
import os
import re
import sys

FATHA, DAMMA, KASRA, SHADDA, SUKUN = '\u064e', '\u064f', '\u0650', '\u0651', '\u0652'
DAGGER = '\u0670'      # alif suscrit
TATWEEL = '\u0640'
HAMZA_ABOVE, HAMZA_BELOW = '\u0654', '\u0655'
HARAKAT = '\u064b-\u0652'

# signes de pause, de prosternation, de récitation : supprimés
DROP = re.compile('[\u06d6-\u06dc\u06de\u06e0\u06e2\u06e3\u06e8\u06e9\u06ea\u06eb\u06ec\u06ed\u08f3\u0656]')
SMALL = '\u06e5\u06e6\u06e7'   # petits wāw, yā'

# mots dont l'écriture courante n'a pas d'alif plein là où le muṣḥaf met l'alif suscrit
STEMS = ('ذلك', 'هذا', 'هذه', 'هذان', 'هذين', 'هؤلاء', 'هكذا', 'لكن', 'أولئك', 'رحمن', 'إله')
PREFIX = re.compile('^[وفبك]{0,2}')
SILENT = '\ue000'   # lettre muette du muṣḥaf (sukūn rond U+0652 dans le texte source)
# verbes au singulier et noms en état construit dont l'alif muet après wāw disparaît à l'écrit
WAW_NO_ALIF = {'يتلو', 'تتلو', 'نتلو', 'أتلو', 'يدعو', 'ندعو', 'أدعو', 'يرجو', 'يعفو',
               'ملاقو', 'أولو', 'بنو', 'يمحو', 'لتتلو', 'نبلو', 'يربو', 'تبلو', 'أشكو', 'ليربو'}

# mots écrits avec un seul lām dans le muṣḥaf (squelette ʿuthmānī → courant)
ONE_LAM = {'اليل': 'الليل', 'التي': None, 'الاتي': 'اللاتي', 'الذان': 'اللذان', 'الاي': 'اللائي'}


def bare(w):
    """Squelette sans voyelles ni signes, pour reconnaître un mot."""
    return re.sub(f'[{HARAKAT}{DAGGER}{TATWEEL}{SMALL}]', '', w)


def keeps_dagger(w):
    b = bare(w).replace(SILENT, '')
    for k in STEMS:
        i = b.find(k)
        if i >= 0 and all(c in 'وفبكلأا' for c in b[:i]):
            return True
    return False


def seat(prev_letter, prev_h, own, nxt):
    """Support de la hamza au milieu du mot, selon les règles de l'écriture courante."""
    if prev_letter in ('ا', DAGGER, 'و') and SUKUN not in prev_h and prev_letter != 'و' or \
            (prev_letter == 'و' and not prev_h):
        # après une voyelle longue : sur la ligne, sauf devant kasra
        return 'ئ' if KASRA in own else 'ء'
    if prev_letter == 'و' and SUKUN in prev_h:
        return 'ء'
    if KASRA in own or KASRA in prev_h or prev_letter in 'يى':
        return 'ئ'
    if DAMMA in own:
        return 'ء' if nxt == 'و' else 'ؤ'
    if DAMMA in prev_h:
        return 'ؤ'
    return 'أ'


def hamzas(w):
    # alif maqṣūra + hamza → ئ ; wāw + hamza → ؤ ; alif + hamza → أ / إ
    w = re.sub(f'\u0649([{HARAKAT}]*)[{HAMZA_ABOVE}{HAMZA_BELOW}]', 'ئ\\1', w)
    w = re.sub(f'\u0648([{HARAKAT}]*){HAMZA_ABOVE}', 'ؤ\\1', w)
    w = re.sub(f'\u0627([{HARAKAT}]*){HAMZA_ABOVE}', 'أ\\1', w)
    w = re.sub(f'\u0627([{HARAKAT}]*){HAMZA_BELOW}', 'إ\\1', w)

    # hamza sur le trait d'allongement (ـٔ) ou hamza seule (ء) au milieu du mot
    def fix(m):
        pl, ph, a, b, nxt = m[1], m[2], m[3] or '', m[4] or '', m[5] or ''
        own = a + b
        before = bare(m.string[:m.start()] + pl).replace(SILENT, '')
        if not before:                                   # hamza en tête de mot
            h = 'إ' if KASRA in own else 'أ'
        else:
            h = seat(pl, ph, own, nxt)
        # hamza + alif de prolongation (plein ou suscrit) → آ, au milieu du mot ou après un préfixe
        initial = re.fullmatch('[وف]?[بلك]?(ال)?', before) is not None
        if FATHA in own and nxt in ('ا', DAGGER) and (h == 'أ' or initial):
            return pl + ph + 'آ'
        return pl + ph + h + own + nxt
    w = re.sub(f'(^|\\S)([{HARAKAT}]*){TATWEEL}([{HARAKAT}]*){HAMZA_ABOVE}([{HARAKAT}]*)(\\S?)', fix, w)
    w = re.sub(f'(\\S)([{HARAKAT}]*)ء()([{HARAKAT}]+)(\\S)', fix, w)
    # hamza seule en tête de mot (ءَأَنتُمْ → أَأَنتُمْ)
    w = re.sub(f'^([وف]{FATHA})?ء([{HARAKAT}]*)',
               lambda m: (m[1] or '') + ('إ' if KASRA in m[2] else 'أ') + m[2], w)
    return w


def word(w):
    # tanwīn devant bā' : voyelle + petit mīm → tanwīn
    w = w.replace(DAMMA + '\u06e2', '\u064c').replace(FATHA + '\u06e2', '\u064b').replace(KASRA + '\u06ed', '\u064d')
    w = DROP.sub('', w)
    # vocatif soudé : يَـٰقَوْمِ → يَا قَوْمِ, يَـٰٓأَيُّهَا → يَا أَيُّهَا, هَـٰٓأَنتُمْ → هَا أَنتُمْ
    m = re.match(f'^([وف]{FATHA})?([يه]{FATHA}){TATWEEL}?{DAGGER}(.+)$', w)
    if m and not keeps_dagger(w) and bare(m[3])[:1] not in ('', 'ذ', 'ؤ', 'ك') and \
            (m[2][0] == 'ي' or bare(m[3])[:1] in ('أ', 'ء', TATWEEL, HAMZA_ABOVE)):
        return (m[1] or '') + m[2] + 'ا ' + word(m[3])
    keep = keeps_dagger(w)
    w = hamzas(w)
    w = w.replace(TATWEEL, '')
    # ءَا / أَا → آ (hamza suivie d'un alif de prolongation)
    w = re.sub(f'[ءأ]{FATHA}ا', 'آ', w)
    # alif suscrit
    if keep:
        w = w.replace(DAGGER, '')
    else:
        w = re.sub(f'و{DAGGER}', 'ا', w)                 # صلوٰة → صلاة
        w = re.sub(f'\u0649{DAGGER}(?=\\S)', 'ا', w)     # ىٰ au milieu du mot → ا
        w = re.sub(f'\u0649{DAGGER}$', '\u0649', w)      # ىٰ final → ى
        w = re.sub(f'{FATHA}?{DAGGER}', FATHA + 'ا', w)
    # hamza finale du muṣḥaf : يَبْدَؤُاْ → يَبْدَأُ, جَزَاؤُاْ → جَزَاءُ
    w = re.sub(f'{FATHA}ؤ{DAMMA}ا{SILENT}$', FATHA + 'أ' + DAMMA, w)
    w = re.sub(f'اؤ{DAMMA}ا{SILENT}$', 'اء' + DAMMA, w)
    # lettres muettes : wāw de أُولَئِكَ gardé ; alif après le wāw du pluriel gardé ; sinon supprimées
    if w.endswith('ا' + SILENT) and re.search(f'و[{HARAKAT}]*ا{SILENT}$', w) and \
            bare(w).replace(SILENT, '')[:-1].lstrip('وف') not in WAW_NO_ALIF and \
            bare(w).replace(SILENT, '')[:-1] not in WAW_NO_ALIF:
        w = w[:-1]
    w = w.replace('و' + SILENT, 'و')
    w = re.sub(f'[اي]{SILENT}', '', w)
    w = w.replace(SILENT, '')
    # pluriel après hamza : جَاءُو → جَاءُوا
    w = re.sub(f'ء{DAMMA}و$', 'ء' + DAMMA + 'وا', w)
    # hamza finale du muṣḥaf : جُزْأًا → جُزْءًا, خَطَأًا → خَطَأً
    w = re.sub(f'{SUKUN}أ\u064bا$', SUKUN + 'ء\u064bا', w)
    w = re.sub(f'{FATHA}أ\u064bا$', FATHA + 'أ\u064b', w)
    # ṣila du pronom (بِهِۦ, لَهُۥ) en fin de mot : supprimée ; ailleurs, petite lettre → lettre pleine
    w = re.sub(f'(ه[{HARAKAT}]*)[\u06e5\u06e6]$', '\\1', w)
    w = w.replace('\u06e5', 'و').replace('\u06e6', 'ي').replace('\u06e7', 'ي')
    # wāw muet de أُولَئِكَ, أُولُو… : pas de sukūn
    w = re.sub(f'(أ{DAMMA}و){SUKUN}', '\\1', w)
    # lām unique du muṣḥaf (اليل → الليل)
    b = re.sub(f'[{HARAKAT}]', '', w)
    pre = PREFIX.match(b)[0] if b else ''
    for k, v in ONE_LAM.items():
        if v and b[len(pre):] == k:
            w = re.sub('^(' + '[^ل]*' + 'ل)', '\\1ل', w, count=1) if not w.startswith('لل') else w
            break
    return w


def line(s):
    s = re.sub('\u06dd[\u0660-\u0669]*', '', s)
    s = s.replace('\u06e4', '')                       # petit madd (allongement de récitation)
    s = s.replace(SUKUN, SILENT)                       # sukūn rond : lettre muette
    s = s.replace('\u06e1', SUKUN)                    # sukūn ʿuthmānī → sukūn
    s = s.replace('\u08f0', '\u064b').replace('\u08f1', '\u064c').replace('\u08f2', '\u064d')
    s = s.replace('\u0671', 'ا')                      # alif waṣla → alif
    s = s.replace('\u06cc', 'ي')                      # yā' sans points du rasm → yā'
    s = re.sub(f'[\u00a0\u2060]+(?={DAGGER})', '', s)  # alif suscrit isolé : on le rattache
    s = s.replace('\u2060', '')
    s = ' '.join(word(w) for w in s.split())
    s = re.sub(f'{FATHA}{FATHA}', FATHA, s)
    s = s.replace('اا', 'ا')
    s = re.sub(f'([اى]){SUKUN}', '\\1', s)             # alif muet ou de prolongation : pas de sukūn
    return re.sub(r'\s+', ' ', s).strip()


def main(src, out):
    with open(out, 'w', encoding='utf-8') as f:
        for n in range(1, 115):
            p = os.path.join(src, f'{n:03d}.txt')
            verses = [l for l in open(p, encoding='utf-8').read().split('\n') if l.strip()]
            for v, t in enumerate(verses, 1):
                f.write(f'{n}|{v}|{line(t)}\n')


if __name__ == '__main__':
    main(*sys.argv[1:3])
