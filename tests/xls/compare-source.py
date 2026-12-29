#!/usr/bin/env python3
"""Independent xlrd BIFF8 source oracle; raw/cell XF/typed value and source layout/style metadata (not Calc recalculation)."""
import sys,xlrd,base64,json,collections,math
p=sys.argv[1]; b=xlrd.open_workbook(p,formatting_info=True);c=collections.Counter();examples=[];head=None;act=[];styles={}
D=lambda s:base64.b64decode(s).decode();H=['','left','center','right','fill','justify','centerContinuous','distributed'];V=['top','center','bottom','justify','distributed'];E=['','thin','medium','dashed','dotted','thick','double','hair','mediumDashed','dashDot','mediumDashDot','dashDotDot','mediumDashDotDot','slantDashDot']
def chk(kind,ok,msg):
 c[kind+'_checked']+=1;c[kind+'_exact']+=bool(ok)
 if not ok and len([e for e in examples if e[0]==kind])<4:examples.append((kind,msg))
def rgb(index):
 val=b.colour_map.get(index)
 if val is None:return 'ffffffff' if index==65 else 'ff000000'
 return 'ff'+''.join(f'{x:02x}'for x in val)
for line in open(sys.argv[2],encoding='utf-8'):
 x=line.rstrip('\n').split('\t');k=x[0]
 if k=='BOOK':head=x;assert int(x[1])==b.nsheets;assert int(x[2])==len(b.xf_list);assert int(x[3])==len(b.font_list);assert (x[4]=='true')==bool(b.datemode);digit=int(x[5])
 elif k=='STYLE':
  i=int(x[1]);styles[i]=x;xf=b.xf_list[i];font=b.font_list[xf.font_index];st=(int(x[2]),int(x[3]));chk('xf_font_format',st==(xf.font_index,xf.format_key),(i,st,xf.font_index,xf.format_key));chk('font',D(x[4])==font.name and abs(float(x[5])-max(1,min(72,font.height/20)))<.001 and (x[6]=='true')==bool(font.bold) and (x[7]=='true')==bool(font.italic) and x[8]==rgb(font.colour_index),(i,x[4:9],font.name,font.height,font.bold,font.italic,font.colour_index));align=xf.alignment;chk('alignment',(x[10],x[11],x[12]=='true')==(H[align.hor_align],V[align.vert_align] if align.vert_align<len(V) else 'bottom',bool(align.text_wrapped)),(i,x[10:13],align.hor_align,align.vert_align,align.text_wrapped));fill=xf.background;want=rgb(fill.pattern_colour_index) if fill.fill_pattern==1 else 'ffffffff';chk('solid_fill',x[13]==want,(i,x[13],want));border=xf.border
  for z,edge in enumerate(('left','top','right','bottom')):
   v=getattr(border,edge+'_line_style');color=getattr(border,edge+'_colour_index');chk('border',x[14+2*z]==E[v] and (v==0 or x[15+2*z]==rgb(color)),(i,edge,x[14+2*z:16+2*z],v,color))
 elif k=='SHEET':act.append({'id':int(x[1]),'name':D(x[2]),'hidden':x[3]=='true','default_width':float(x[4]),'default_height':float(x[5]),'freeze':tuple(map(int,x[6:8])),'grid':x[8]=='true','cols':{},'rows':{},'merges':[],'cells':{}})
 elif k=='COL':act[-1]['cols'][int(x[1])]=float(x[2])
 elif k=='ROW':act[-1]['rows'][int(x[1])]=float(x[2])
 elif k=='MERGE':act[-1]['merges'].append(tuple(map(int,x[1:5])))
 elif k=='CELL':act[-1]['cells'][int(x[1])-1,int(x[2])]=(int(x[3]),int(x[4]),x[5]=='true',D(x[6]),D(x[7]))
for a,s in zip(act,b.sheets()):
 i=a['id'];assert a['name']==s.name;chk('hidden',a['hidden']==bool(s.visibility),(i,a['hidden'],s.visibility));exp=(min(32,s.horz_split_pos),min(32,s.vert_split_pos)) if s.panes_are_frozen else (0,0);chk('freeze',a['freeze']==exp,(i,a['freeze'],exp));chk('grid',a['grid']==bool(s.show_grid_lines),(i,a['grid'],s.show_grid_lines));want={(r1+1,c1,r2,c2-1) for r1,r2,c1,c2 in s.merged_cells};got=set(a['merges']);c['merges_checked']+=len(want);c['merges_exact']+=len(want&got)
 if want!=got:examples.append(('merge',(i,list(want-got)[:3],list(got-want)[:3])))
 for col,v in s.colinfo_map.items():
  width=.01 if v.hidden else max(.01,min(4096,math.floor(((v.width+math.floor(128/digit))/256)*digit)));actual=a['cols'].get(col,a['default_width']);chk('column_width',abs(actual-width)<.002,(i,col,actual,width,v.width))
 for row,v in s.rowinfo_map.items():
  height=.01 if v.hidden else max(.01,min(546,v.height/15));actual=a['rows'].get(row+1,a['default_height']);chk('row_height',abs(actual-height)<.002,(i,row,actual,height,v.height))
 for (r,col),(xf,typ,blank,raw,display) in a['cells'].items():
  if r>=s.nrows or col>=s.ncols:chk('record_presence',False,(i,r,col,raw));continue
  cell=s.cell(r,col);chk('record_presence',True,None);chk('cell_xf',xf==s.cell_xf_index(r,col),(i,r,col,xf,s.cell_xf_index(r,col)))
  if blank:chk('blank',cell.ctype in (0,6) and raw=='',(i,r,col,cell.ctype,raw));continue
  if cell.ctype in (2,3):ok=typ==0 and float(raw)==cell.value
  elif cell.ctype==1:ok=typ==1 and raw==cell.value
  elif cell.ctype==4:ok=typ==2 and raw==('TRUE' if cell.value else 'FALSE')
  elif cell.ctype==5:ok=typ==3 and raw==xlrd.error_text_from_code[cell.value]
  else:ok=raw==''
  chk('raw_value',ok,(i,r,col,raw,cell.value,cell.ctype,typ))
 for r in range(s.nrows):
  for col,cell in enumerate(s.row(r)):
   if cell.ctype not in (0,6):chk('source_nonempty', (r,col) in a['cells'],(i,r,col,cell.value))
print(json.dumps(dict(sheets=len(act),counts=c,examples=examples),indent=2,ensure_ascii=False,default=str))
