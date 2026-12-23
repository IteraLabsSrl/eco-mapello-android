import { company, assistantLink } from '../../src/services/company.js';
import { build } from 'vite';
import { events, ics, personal, types, source } from './calendar.js';
import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { createHash } from 'node:crypto';
import assert from 'node:assert/strict';

const here = fileURLToPath(new URL('.',import.meta.url));
const city = here+'../../../cities/acireale/';
const out = here+'../../../output/acireale/';
const site = out+'web/';
await mkdir(site,{recursive:true});
for(const id of ['acireale', 'ron1','ron2','mascali']){
const zone=id.startsWith('ron')?id.at(-1):'';
const mascali=id==='mascali';
const name=zone?'Roncadelle':mascali?'Mascali':'Acireale';
const url=zone?'https://www.apricaspa.it/it/roncadelle/servizi/raccolta-differenziata':mascali?'https://ecolandiasrl.it/comune-di-mascali/':source;
const dir=here+'../'+name.toLowerCase()+'/';
const label=zone?name+' · Zona '+zone:name;
const {output} = await build({
  root:here, configFile:false, envDir:false, publicDir:false,
  resolve:{alias:[{find:/^\.\/guideData\.js$/,replacement:dir+'guideData.js'},{find:/^\.\/town\.js$/,replacement:dir+'town.js'}]},
  build:{write:false, minify:false, cssMinify:false, cssCodeSplit:false, target:'es2020', assetsInlineLimit:100000, modulePreload:false,
    rollupOptions:{input:here+'main.js',output:{format:'iife'}}}
});
const script = output.find(part=>part.isEntry).code;
const style = output.find(part=>part.fileName.endsWith('.css')).source;
assert.equal(output.filter(part=>part.type==='chunk').length,1);
const notices = (await Promise.all(['../../../LICENSE','../../node_modules/lucide/LICENSE'].map(path=>readFile(here+path,'utf8')))).join('\n');
const images=zone?out+'ron/':mascali?out+'mascali/':site;
await mkdir(images,{recursive:true});
for(const size of [192,512]){
  execFileSync('magick',[city+'../'+name.toLowerCase()+'/icon.png','-resize',String(size),'-strip',images+size+'.png']);
}
const icon = 'data:image/png;base64,'+(await readFile(images+'192.png')).toString('base64');
const html = `<!doctype html>
<html lang="it"><head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="theme-color" content="${mascali?'#322343':zone?'#212050':'#064665'}">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data: 'self'; worker-src 'self'; manifest-src 'self'; base-uri 'none'; form-action 'none'">
<title>Eco ${label} · Raccolta differenziata</title>
<link rel="icon" href="${icon}">
<style>${style}</style></head>
<body data-city="${id}" class="${zone?'roncadelle':mascali?'mascali':''}" data-zone="${zone}"><header id="app-header"><div class="eco-bar">
<a id="home-logo-link" href="#/"><img width="40" height="40" alt="" src="${icon}">Eco ${label}</a>
<nav aria-label="Principale"></nav><button id="reading-mode" aria-label="Testo grande">A<span>A</span></button>
</div></header>
<main id="app-content" tabindex="-1" class="main-container"></main>
<nav id="app-mobile-nav" aria-label="Principale"></nav>
<footer id="app-footer"><p id="footer-disclaimer"><strong>App non ufficiale.</strong> Progetto di Itera Labs Srl, senza affiliazione con il Comune di ${name} o il gestore. Dati informativi. Per festività, scioperi e variazioni fanno fede il <a href="${url}">calendario</a> e gli avvisi del Comune. Nei limiti di legge, Itera Labs declina ogni responsabilità per mancate raccolte e sanzioni.</p>
<div class="eco-links"><a href="#/info">Fonti e privacy</a>${assistantLink(id)}</div><p class="eco-company">${company}</p></footer>
<script>${script.replaceAll(/<\/script/gi,'<\\/script')}</script>
</body></html><!--\n${notices}\n-->`;
if(zone || mascali){
  await writeFile(out+(mascali?'Eco-Mascali-offline.html':'Eco-Roncadelle-'+zone+'.html'),html);
  continue;
}
assert(!/mapello|silea|firebase|sacco plt/i.test(html),'Unexpected references to another city');
await writeFile(out+'Eco-Acireale-offline.html', html);
}
