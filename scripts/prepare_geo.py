#!/usr/bin/env python3
"""Build a compact offline US ZIP/city centroid index with attribution."""
import csv, io, math, re, sys, unicodedata, urllib.request, zipfile
from collections import defaultdict
from pathlib import Path

OUT=Path("app/src/main/assets")
GEONAMES="https://download.geonames.org/export/zip/US.zip"
FALLBACK="https://raw.githubusercontent.com/vega/vega-datasets/main/data/zipcodes.csv"
STATES=dict(x.split(":") for x in "AL:Alabama|AK:Alaska|AZ:Arizona|AR:Arkansas|CA:California|CO:Colorado|CT:Connecticut|DE:Delaware|DC:District of Columbia|FL:Florida|GA:Georgia|HI:Hawaii|ID:Idaho|IL:Illinois|IN:Indiana|IA:Iowa|KS:Kansas|KY:Kentucky|LA:Louisiana|ME:Maine|MD:Maryland|MA:Massachusetts|MI:Michigan|MN:Minnesota|MS:Mississippi|MO:Missouri|MT:Montana|NE:Nebraska|NV:Nevada|NH:New Hampshire|NJ:New Jersey|NM:New Mexico|NY:New York|NC:North Carolina|ND:North Dakota|OH:Ohio|OK:Oklahoma|OR:Oregon|PA:Pennsylvania|RI:Rhode Island|SC:South Carolina|SD:South Dakota|TN:Tennessee|TX:Texas|UT:Utah|VT:Vermont|VA:Virginia|WA:Washington|WV:West Virginia|WI:Wisconsin|WY:Wyoming|PR:Puerto Rico|GU:Guam|VI:Virgin Islands|AS:American Samoa|MP:Northern Mariana Islands".split("|"))

def norm(s):
    return re.sub("[^a-z0-9]","",unicodedata.normalize("NFKD",s).lower())

def fetch(url):
    req=urllib.request.Request(url,headers={"User-Agent":"AuctionSearchWatch/1.4.1 (offline postal data build)"})
    with urllib.request.urlopen(req,timeout=60) as r:return r.read(40_000_000)

def geo_rows(data):
    with zipfile.ZipFile(io.BytesIO(data)) as z:
        rows=z.read("US.txt").decode("utf-8").splitlines()
    for r in csv.reader(rows,delimiter="\t"):
        if len(r)>=11 and r[0]=="US":yield r[1],r[2],r[4],r[3],r[9],r[10]

def vega_rows(data):
    for r in csv.DictReader(io.StringIO(data.decode("utf-8-sig"))):
        st=r["state"].strip().upper();yield str(r["zip_code"]).zfill(5),r["city"],st,STATES.get(st,st),r["latitude"],r["longitude"]

def make_index(rows):
    zip_points=defaultdict(dict);city_points=defaultdict(dict)
    for code,city,st,state,lat,lon in rows:
        try:lat,lon=float(lat),float(lon)
        except (TypeError,ValueError):continue
        code=code.strip();city=city.strip();st=st.strip().upper();state=state.strip()
        if not (re.fullmatch(r"\d{5}",code) and st in STATES and city and math.isfinite(lat) and math.isfinite(lon) and -90<=lat<=90 and -180<=lon<=180 and (lat!=0 or lon!=0)):continue
        label=city+", "+st
        zip_points[code][(lat,lon)]=label
        for key in {norm(city)+"|"+norm(st),norm(city)+"|"+norm(state),norm(city)+"|"+norm(STATES[st])}:
            if key.split("|")[0]:city_points[key][code]=(lat,lon,label)
    def centroid(values):
        return sum(p[0] for p in values)/len(values),sum(p[1] for p in values)/len(values)
    out=[]
    for key,points in sorted(zip_points.items()):
        lat,lon=centroid(list(points));label=sorted(points.values())[0]
        out.append(f"Z\t{key}\t{lat:.5f}\t{lon:.5f}\t{label}")
    for key,points in sorted(city_points.items()):
        rows=list(points.values());lat,lon=centroid(rows)
        out.append(f"C\t{key}\t{lat:.5f}\t{lon:.5f}\t{rows[0][2]}")
    return out,len(zip_points),len(city_points)

if __name__=="__main__":
    if "--test" in sys.argv:
        lines,n,c=make_index([("00501","Holtsville","NY","New York","40.8","-73.04"),("64063","Lee's Summit","MO","Missouri","38.92","-94.38"),("64101","Kansas City","MO","Missouri","39.1","-94.6"),("00000","Bad","MO","Missouri","nan","-94")])
        assert n==3 and any(x.startswith("Z\t00501\t") for x in lines)
        assert any(x.startswith("C\tleessummit|missouri\t") for x in lines)
        assert not any("00000" in x for x in lines)
        print("Geo index fixture passed");sys.exit(0)
    try:
        lines,n,c=make_index(geo_rows(fetch(GEONAMES)))
        if n<30000:raise ValueError("US postal data incomplete")
        attribution="US ZIP and city estimates derived from GeoNames (geonames.org/export/zip/), CC BY 3.0. City points are averages of postal-code coordinates. Data may be approximate or incomplete. https://creativecommons.org/licenses/by/3.0/"
    except Exception as e:
        print("GeoNames download unavailable:",type(e).__name__,str(e)[:140])
        try:
            fallback=fetch(FALLBACK)
        except Exception:
            fallback=fetch("https://vega.github.io/vega-datasets/data/zipcodes.csv")
        lines,n,c=make_index(vega_rows(fallback))
        if n<30000:raise ValueError("Fallback US postal data incomplete")
        attribution="US ZIP and city estimates derived from GeoNames via the vega-datasets historical ZIP snapshot (2017), CC BY 4.0. ZIP changes since that snapshot may be missing. City points are averages of postal-code coordinates. https://creativecommons.org/licenses/by/4.0/"
    OUT.mkdir(parents=True,exist_ok=True)
    (OUT/"geo_index.tsv").write_text("\n".join(lines)+"\n",encoding="utf-8")
    (OUT/"geo_attribution.txt").write_text(attribution+"\n",encoding="utf-8")
    print(f"Packaged {n:,} US ZIP codes and {c:,} city/state keys")
