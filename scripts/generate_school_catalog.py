#!/usr/bin/env python3
"""Generate reproducible school inventory; factual listing never implies tested import."""
import argparse,copy,hashlib,json,re
from collections import Counter,defaultdict
from pathlib import Path
from catalog_url_safety import audit
from catalog_ownership import apply_ownership
from routable_types import routable_types
ROUTABLE_PROTOCOL_TYPES=routable_types()
ROOT=Path(__file__).resolve().parents[1]
DATA=ROOT/'scripts/data'
def read(name):
 value=json.loads((DATA/name).read_text())
 findings=audit(value,name)
 if findings:raise ValueError('Unsanitized URL parameters in '+name+': '+str(findings))
 return value
def encoded(data):return json.dumps(data,ensure_ascii=False,indent=2)+chr(10)
def source_digest(path):
 raw=path.read_bytes().replace(b'\r\n',b'\n').replace(b'\r',b'\n')
 return hashlib.sha256(raw).hexdigest()
def norm(name):return name.strip()
def is_grad(name):return '研究生' in name

def generate():
 renames=read('school_catalog_renames.json'); canonical=lambda name:renames.get(norm(name),{}).get('newName',norm(name))
 baseline=read('school_catalog_baseline.json'); official=read('official_schools.json'); wakeup=read('wakeup_school_sources.json'); pinyin=read('school_catalog_pinyin.json'); admissions=read('school_import_admissions.json')
 domain_reference=read('school_catalog_domain_reference.json')
 rows=copy.deepcopy(baseline); by_name={norm(r['name']):r for r in rows}; source_links=defaultdict(list); official_links=defaultdict(list)
 # Baseline fields are preserved byte-for-value; their pre-existing stable keys stay valid.
 def key(row):return row.get('catalogId') or row['sortKey']+'_'+row['name']
 def make(name,identity,sort_key=None):
  py=pinyin.get(name,'');initial=(sort_key or (py[:1].upper() if py and py[:1].isalpha() else '#'))
  row={'sortKey':initial,'name':name,'url':'','type':None,'status':'grad_pending' if is_grad(name) else 'pending','aliases':[],'sortKeyFull':py,'enableFetch':False,'catalogId':identity}
  rows.append(row);by_name[name]=row;return row
 # Independently researched portals must pass the new-school ownership check.
 for portal in read('school_portal_candidates.json'):
  name=norm(portal['name'])
  assert name not in by_name and portal['type'] in ROUTABLE_PROTOCOL_TYPES, name
  row=make(name,portal['catalogId'],portal['sortKey'])
  row.update(url=portal['url'],type=portal['type'],aliases=portal['aliases'],status='unverified')
 # School codes identify official rows; exact names are the only automatic cross-source join.
 for src in official:
  name=norm(src['name']); row=by_name.get(name)
  if row is None: row=make(name,src['id'])
  official_links[key(row)].append({'sourceId':src['source_id'],'sourceRow':src.get('source_row'),'sourceSchoolId':src['id'],'match':'exact-name','name':src['name']})
 for src in wakeup['records']:
  name=canonical(src['name']);row=by_name.get(name)
  if row is None: row=make(name,'wakeup:'+hashlib.sha256(('wakeup-school-v1'+chr(0)+name).encode()).hexdigest()[:20],src.get('sortKey'))
  source_links[key(row)].append({'sourceId':src['sourceId'],'sourceRow':src['sourceRow'],'match':'explicit-rename' if name!=norm(src['name']) else 'trimmed-exact-name','sourceName':src['sourceName']})
  # Public-page evidence stays unverified; explicit authenticated-import reports may promote it.
 baseline_names={norm(x['name']) for x in baseline}; accepted=[]
 for decision in admissions:
  name=canonical(decision['name']);row=by_name.get(name)
  if row is None or name in baseline_names:continue
  url=decision['probe']['finalUrl']
  mapped=decision['mappedType']
  if not url or mapped not in ROUTABLE_PROTOCOL_TYPES:continue  # no declared parser: stays pending, never operational
  verified=decision.get('authenticatedImportTested') is True and decision.get('status')=='supported' and bool(decision.get('verification'))
  row.update(url=url,type=mapped,status=('grad_supported' if is_grad(name) else 'supported') if verified else ('grad_unverified' if is_grad(name) else 'unverified'),enableFetch=False)
  accepted.append({'catalogId':key(row),'name':name,'url':url,'type':row['type'],'sourceId':decision['sourceId'],'sourceRow':decision['sourceRow'],'checkedAt':decision['probe']['checkedAt'],'http':decision['probe']['http'],'title':decision['probe'].get('title'),'fingerprints':decision['probe'].get('fingerprints',[]),**({'authenticatedImportTested':True} if verified else {}),'limitation':decision['verification']})
 assert rows[:len(baseline)]==baseline,'Existing school fields changed before ownership review'
 ownership=apply_ownership(rows,read('school_url_evidence.json'),baseline_names,renames,head_rows=domain_reference)
 decisions={x['catalogId']:x for x in ownership}
 accepted=[dict(x, url=decisions[x['catalogId']]['operationalUrl'],ownershipAction=decisions[x['catalogId']]['action']) for x in accepted if decisions[x['catalogId']]['operationalUrl']]
 rows=rows[:len(baseline)]+sorted(rows[len(baseline):],key=lambda x:(x['sortKey'],x['sortKeyFull'],x['name']))
 # 2026-12-02 recovery: sub-agent reviewed entries (public GET body check, domain ownership, routable type) re-enter as unverified only; never supported.
 recovery=read('school_recovery_accepts.json')
 for rec in recovery:
  rname=canonical(rec['name']);row=by_name.get(rname)
  assert row is not None and row.get('status') in ('pending','grad_pending') and not row['url'],'recovery target must be a pending row: '+rname
  assert rec['type'] in ROUTABLE_PROTOCOL_TYPES,'recovery type not routable: '+rname
  row.update(url=rec['url'],type=rec['type'],status='grad_unverified' if is_grad(rname) else 'unverified',enableFetch=False)
 # 2026-12-01 owner decision: rows with no operational entry URL are never shipped (loadSchools hides them anyway, and they only bloat the asset).
 # Source files stay untouched, so the pruned names remain reproducible from official_schools.json / wakeup_school_sources.json.
 pruned=[x for x in rows[len(baseline):] if x.get('status') in ('pending','grad_pending') and not x['url']]
 pruned_ids={key(x) for x in pruned}
 rows=[x for x in rows if key(x) not in pruned_ids]
 ids=[key(x) for x in rows];assert len(ids)==len(set(ids))
 assert len(rows)+len(pruned)==len(by_name)
 assert all(x['name'] in by_name for x in official)
 assert all(canonical(x['name']) in by_name for x in wakeup['records'])
 assert all(not x['url'] and x['type'] is None for x in rows if x.get('status') in ('pending','grad_pending'))
 verified_ids={key(by_name[canonical(x['name'])]) for x in admissions if x.get('authenticatedImportTested') is True and x.get('status')=='supported' and x.get('verification')}
 assert all(x.get('status') not in ('supported','grad_supported') or key(x) in verified_ids for x in rows[len(baseline):])
 sources=[]
 for source_file in ('school_catalog_baseline.json','school_portal_candidates.json','official_schools.json','wakeup_school_sources.json','school_catalog_pinyin.json','school_import_admissions.json','school_catalog_renames.json','school_url_evidence.json','school_catalog_domain_reference.json','school_recovery_accepts.json'):
  path=DATA/source_file
  sources.append({'path':path.relative_to(ROOT).as_posix(),'sha256':source_digest(path)})
 manifest={'generatedAsOf':'2026-10-14','baselineCount':len(baseline),'catalogCount':len(rows),'prunedNoEntryCount':len(pruned),'statusCounts':dict(Counter(x.get('status','supported') for x in rows)),'sourceCounts':{'official':len(official),'wakeupSchoolSourceRows':len(wakeup['records']),'wakeupExcludedTemplateRows':len(wakeup['excludedTemplates'])},'coverage':{'officialMissing':[],'wakeupMissing':[]},'sources':sources,'matchingPolicy':'Exact trimmed full names plus reviewed school_catalog_renames.json; no fuzzy aliases or graduate/campus suffix removal. Historical source rows remain independently traceable.','sourceLinks':{k:official_links[k]+source_links[k] for k in ids if official_links[k] or source_links[k]}}
 manifest['ownershipAudit']={'evidenceCounts':dict(Counter(x['ownershipStatus'] for x in ownership)), 'actions':dict(Counter(x['action'] for x in ownership)), 'decisions':ownership}
 links=manifest.pop('sourceLinks');return rows,manifest,accepted,links

def main():
 args=argparse.ArgumentParser();args.add_argument('--check',action='store_true');opts=args.parse_args();rows,manifest,accepted,links=generate()
 assert not audit(rows,'generated-catalog'), 'Unsafe operational URL in generated catalog'
 assert all('REDACTED' not in row.get('url','') for row in rows), 'Redacted provenance URL cannot be operational'
 outputs={'app/src/main/assets/schools.json':rows,'docs/catalog/manifest.json':manifest,'docs/catalog/import-admissions.json':accepted,'docs/catalog/source-links.json':links}
 for name,value in outputs.items():
  path=ROOT/name;text=encoded(value)
  if opts.check: assert path.read_text()==text,'Stale generated output: '+name
  else:path.parent.mkdir(parents=True,exist_ok=True);path.write_text(text)
 print(encoded({k:manifest[k] for k in ('baselineCount','catalogCount','statusCounts','sourceCounts')}))
if __name__=='__main__':main()
