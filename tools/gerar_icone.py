"""Desenha o ícone do JA Agenda (calendário com um balão de mensagem e as letras JA)."""
import os
from PIL import Image, ImageDraw, ImageFont

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'res')
S = 1024
FONTE = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
ROXO, ESCURO, LARANJA, BRANCO = (59, 58, 143, 255), (42, 41, 107, 255), (233, 161, 59, 255), (255, 255, 255, 255)

def arte():
    """Desenho central, fundo transparente, dentro da área segura."""
    im = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([262, 292, 762, 752], radius=72, fill=BRANCO)
    d.rounded_rectangle([262, 292, 762, 412], radius=72, fill=LARANJA)
    d.rectangle([262, 370, 762, 412], fill=LARANJA)
    for x in (372, 652):
        d.rounded_rectangle([x - 22, 250, x + 22, 340], radius=22, fill=BRANCO)
    f = ImageFont.truetype(FONTE, 210)
    d.text((512, 578), 'JA', font=f, fill=ROXO, anchor='mm')
    return im

def salvar(im, pasta, nome, lado):
    im.resize((lado, lado), Image.LANCZOS).save(os.path.join(RES, pasta, nome), optimize=True)

a = arte()
cheio = Image.new('RGBA', (S, S), (0, 0, 0, 0))
ImageDraw.Draw(cheio).rounded_rectangle([40, 40, S - 40, S - 40], radius=230, fill=ROXO)
grande = a.resize((int(S * 1.3),) * 2, Image.LANCZOS)
corte = (grande.width - S) // 2
cheio.alpha_composite(grande.crop((corte, corte, corte + S, corte + S)))
for pasta, k in (('mipmap-mdpi', 1), ('mipmap-hdpi', 1.5), ('mipmap-xhdpi', 2), ('mipmap-xxhdpi', 3), ('mipmap-xxxhdpi', 4)):
    salvar(cheio, pasta, 'ic_launcher.png', int(48 * k))
    salvar(a, pasta, 'ic_frente.png', int(108 * k))
cheio.resize((512, 512), Image.LANCZOS).save(os.path.join(os.path.dirname(RES), '..', '..', '..', 'icone-512.png'))
open(os.path.join(RES, 'mipmap-anydpi-v26', 'ic_launcher.xml'), 'w').write(
    '<?xml version="1.0" encoding="utf-8"?>\n'
    '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
    '    <background android:drawable="@color/primaria" />\n'
    '    <foreground android:drawable="@mipmap/ic_frente" />\n'
    '</adaptive-icon>\n')
