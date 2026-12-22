import sys, zipfile, re
import xml.etree.ElementTree as E
N='{http://schemas.openxmlformats.org/spreadsheetml/2006/main}'
def rows(path, sheet=1):
    z=zipfile.ZipFile(path); ss=[]
    if 'xl/sharedStrings.xml' in z.namelist():
        for si in E.fromstring(z.read('xl/sharedStrings.xml')): ss.append(''.join(t.text or '' for t in si.iter(N+'t')))
    out=[]
    for r in E.fromstring(z.read(f'xl/worksheets/sheet{sheet}.xml')).iter(N+'row'):
        d={}
        for c in r.iter(N+'c'):
            col=re.match('[A-Z]+',c.get('r')).group(); i=0
            for ch in col: i=i*26+ord(ch)-64
            v=c.find(N+'v'); t=c.get('t')
            if t=='inlineStr': x=''.join(k.text or '' for k in c.iter(N+'t'))
            elif v is None: continue
            else: x=ss[int(v.text)] if t=='s' else v.text
            d[i-1]=x
        out.append(d)
    return out
if __name__=='__main__':
    R=rows(sys.argv[1]); h=R[0]; print(len(R)); print([h[k] for k in sorted(h)])
    for r in R[1:4]+R[500:502]: print({h[k]:r[k] for k in sorted(r) if k in h and (k<30 or 'unit' in h[k])})
