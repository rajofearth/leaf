#!/usr/bin/env python3
"""Independent source XML oracle, per-slide paragraph multiplicity, object frames and embedded raster positions."""
import sys,zipfile,xml.etree.ElementTree as E,json,base64,collections,re
T='{urn:oasis:names:tc:opendocument:xmlns:text:1.0}';D='{urn:oasis:names:tc:opendocument:xmlns:drawing:1.0}';O='{urn:oasis:names:tc:opendocument:xmlns:office:1.0}';S='{urn:oasis:names:tc:opendocument:xmlns:style:1.0}';X='{http://www.w3.org/1999/xlink}';V='{urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0}';P='{urn:oasis:names:tc:opendocument:xmlns:presentation:1.0}'
def txt(n):
 if n.tag==T+'s':return ' '*int(n.get(T+'c','1'))
 if n.tag==T+'line-break':return '\n'
 if n.tag==T+'tab':return '\t'
 if n.tag==D+'frame':return ''
 return (n.text or '')+''.join(txt(k)+(k.tail or '') for k in n)
def pt(v):
 if not v:return 0
 m=re.fullmatch(r'([-+\d.]+)(cm|in|mm|pt|px)',v)
 return float(m[1])*{'cm':72/2.54,'in':72,'mm':72/25.4,'pt':1,'px':.75}[m[2]] if m else 0
with zipfile.ZipFile(sys.argv[1]) as z:
 root=E.fromstring(z.read('content.xml'));pages=root.find(O+'body/'+O+'presentation').findall(D+'page');st=E.fromstring(z.read('styles.xml'));masters={x.get(S+'name'):x for x in st.iter(S+'master-page')};layouts={x.get(S+'name'):x for x in st.iter(S+'page-layout')}
 act=[];size=None
 for line in open(sys.argv[2]):
  v=line.rstrip('\n').split('\t');
  if v[0]=='DECK':size=(int(v[1]),float(v[2]),float(v[3]),int(v[4]));
  elif v[0]=='SLIDE':act.append({'name':base64.b64decode(v[2]).decode(),'paras':[], 'shapes':[], 'vectors':[]})
  elif v[0]=='PARA':act[-1]['paras'].append(base64.b64decode(v[2]).decode())
  elif v[0]=='SHAPE':
   box=tuple(map(float,v[2:6]));act[-1]['shapes'].append((box,v[7],v[8]));
   if len(v)>13 and v[13]:act[-1]['vectors'].append((box,v[13]))
 assert size[0]==len(pages)==len(act)
 styles={(n.get(S+'family'),n.get(S+'name')):n for doc in (st,root) for n in doc.iter(S+'style')};fillImages={n.get(D+'name'):n.get(X+'href') for doc in (st,root) for n in doc.iter(D+'fill-image')}
 check=collections.Counter();miss=[];maxerror=0
 for j,(page,a) in enumerate(zip(pages,act)):
  assert page.get(D+'name')==a['name'];master=masters[page.get(D+'master-page-name')];layout=layouts[master.get(S+'page-layout-name')][0];assert abs(size[1]-pt(layout.get('{urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0}page-width')))<.01
  paras=[];expected_images=[];frames=[];expected_vectors=[]
  def rec(n):
   if n.tag==P+'notes':return
   if n.tag in (T+'p',T+'h'):
    t=txt(n)
    if t.strip():paras.append(t)
    return
   if n.tag in (D+'frame',D+'custom-shape',D+'rect',D+'ellipse'):
    box=tuple(pt(n.get(V+k)) for k in ('x','y','width','height')); img=n.find(D+'image'); table=n.find('{urn:oasis:names:tc:opendocument:xmlns:table:1.0}table'); t='table' if table is not None else 'shape'
    if img is not None and table is None:
     href=img.get(X+'href','');check['source_image_occurrences']+=1
     if re.search(r'\.(png|jpe?g|gif|bmp|webp)$',href,re.I):expected_images.append((box,href))
     elif href.endswith('.svg'):expected_vectors.append((box,href))
    style=styles.get(('graphic',n.get(D+'style-name'))); props=style.find(S+'graphic-properties') if style is not None else None
    if props is not None and props.get(D+'fill')=='bitmap':
     href=fillImages.get(props.get(D+'fill-image-name'),'');
     if href.endswith('.svg'):expected_vectors.append((box,href))
    # Bound to visible non-empty source text/table/image geometry, exclude unsupported vector-only and placeholders.
    if not n.get(D+'transform') and (table is not None or any(txt(p).strip() for p in n.iter(T+'p'))):frames.append((box,t))
   for ch in n:rec(ch)
  for ch in page:rec(ch)
  expected=collections.Counter(paras);actual=collections.Counter(a['paras']);match=expected&actual;check['source_paragraphs']+=sum(expected.values());check['exact_paragraphs']+=sum(match.values());check['extra_model_paragraphs']+=sum((actual-expected).values());
  if expected-actual:miss.append((j+1,list((expected-actual).items())[:2]))
  for box,im in expected_images:
   check['raster_frames']+=1;err=min((max(abs(q-r)for q,r in zip(box,b))for b,path,t in a['shapes'] if path==im),default=999);maxerror=max(maxerror,err)
   if err<.01:check['matched_raster_frames']+=1
  for box,im in expected_vectors:
   check['svg_frames']+=1;err=min((max(abs(q-r)for q,r in zip(box,b))for b,path in a['vectors'] if path==im),default=999)
   if err<.01:check['matched_svg_frames']+=1;maxerror=max(maxerror,err)
  for box,t in frames:
   check['source_text_table_frames']+=1;err=min((max(abs(q-r)for q,r in zip(box,b))for b,path,k in a['shapes'] if k==t),default=999)
   if err<.01:check['matched_text_table_frames']+=1;maxerror=max(maxerror,err)
 print(json.dumps(dict(check,slides=len(pages),max_matched_frame_error_pt=maxerror,model_partial_items=size[3],missing_examples=miss),indent=2,ensure_ascii=False))
