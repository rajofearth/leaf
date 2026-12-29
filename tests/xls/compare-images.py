#!/usr/bin/env python3
"""Actual Calc PDF and actual baseline/new native Canvas, only cropping/resizing captured source renders."""
import sys,fitz
from PIL import Image,ImageDraw,ImageFont
from pathlib import Path
out=Path(sys.argv[1]);native=Path('qa-host-test/xls-qa12');font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',22)
doc=fitz.open('reference/xls-pdf/reoffending-2010.pdf');p=doc[1];pix=p.get_pixmap(matrix=fitz.Matrix(1.4,1.4),alpha=False);ref=Image.frombytes('RGB',(pix.width,pix.height),pix.samples);before=Image.open(native/'reoffending-before-native.png').convert('RGB').crop((0,0,900,520));after=Image.open(native/'reoffending-styled-native.png').convert('RGB').crop((0,0,670,520));
def panels(items,name,size=740):
 ps=[]
 for label,im in items:ps.append((label,im.resize((size,round(im.height*size/im.width)),Image.Resampling.LANCZOS)))
 sheet=Image.new('RGB',(size*len(ps)+40*(len(ps)+1),max(im.height for _,im in ps)+90),'#e8edf0');dr=ImageDraw.Draw(sheet)
 for j,(title,im) in enumerate(ps):x=40+j*(size+40);dr.text((x,18),title,font=font,fill='#17222f');sheet.paste(im,(x,58))
 sheet.save(out/name)
panels([('Actual previous QA11 • raw grid',before),('Leaf QA12 • source styled grid',after),('LibreOffice Calc • fresh PDF',ref)],'reoffending-table1-comparison.png')
p=doc[4];rect=fitz.Rect(0,0,p.rect.width,min(450,p.rect.height));pix=p.get_pixmap(matrix=fitz.Matrix(1.4,1.4),clip=rect,alpha=False);ref=Image.frombytes('RGB',(pix.width,pix.height),pix.samples);after=Image.open(native/'reoffending-table4-native.png').convert('RGB').crop((0,0,850,650));panels([('Leaf QA12 • native actual Table 4',after),('LibreOffice Calc • source top crop',ref)],'reoffending-table4-comparison.png')
