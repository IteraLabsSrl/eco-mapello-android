import { entries } from './guideData.js';
import { schedule, reminderEvents, reminderPanel, attachReminders } from './reminders.js';
import './style.css';
import {zone,place,town,source} from './town.js';
import {windowText,opening,previousEvening,closing} from './calendar.js';
import { createIconHTML as icon } from '../../src/utils.js';
import { stored } from '../../src/services/storage.js';
import { searchGuide } from '../../src/services/guide.js';
import { mountGuideCamera } from '../../src/ui/guideCamera.js';
import { parseLabel, suggestLabel } from '../../src/services/packaging.js';
import { localTime, plus, covered, personal, dateText, names, types, nextPickup, ics, monthURL, start, end } from './calendar.js';

const $ = id=>document.getElementById(id);
const app = $('app-content');
const key = town+'.';
let storage;
try { storage = window.localStorage; } catch { /* Session only */ }
const cal = personal(storage);
const remember = (name,val)=>{ try { storage?.setItem(key+name,val); } catch { /* Session only */ } };
let large = stored(key+'large')==='true';
let clock = localTime();
const clamp = day=>day<start?start:day>end?end:day;
let selected = clamp(clock.day);
let unmount;
const pages = { '':['Oggi','Home'], calendario:['Calendario','CalendarDays'], guida:['Guida','BookOpen'], info:['Info','Info'] };
const external = (url,text)=>`<a href="${url}" target="_blank" rel="noopener noreferrer">${text} ${icon('ExternalLink')}</a>`;
const mascali=town==='mascali';
const booking=zone||mascali?source:'https://www.comune.acireale.ct.it/it/garbage-collections';
const glossary=mascali?monthURL():zone?source:'https://www.comune.acireale.ct.it/it/garbage-glossary';
const available = day=>covered(day)?cal.materials(day):[];
const note = day=>cal.has(day)?' · Modifica personale':'';
// Keep full local terminology in the selected day and the accessible cell name.
const shortNames = {CARTA:'Carta',RSU:'Residuo',VERDE:'Sfalci',INGOMBRANTI:'Ingombranti e RAEE',PLASTICA:'Plastica'};
const pills = (ids,compact=false)=>ids.map(id=>id==='PANNOLINI'
  ? `<span class="material waste-PANNOLINI" aria-label="Pannolini e pannoloni" title="Pannolini e pannoloni">${icon('Baby')}<span>Pannolini</span></span>`
  : `<span class="material waste-${id}" title="${types[id][0]}">${icon(types[id][1])}<span>${compact && zone && shortNames[id] || types[id][0]}</span></span>`).join('');
const materials = day=>!covered(day)?'Calendario non disponibile':available(day).length?pills(available(day)):'Nessun ritiro previsto';
const dateLabel = day=>dateText(day)+note(day);
const readable = day=>day.split('-').reverse().join('/');
const route = ()=>location.hash.slice(2);
function go(page){
  if(route()===page) render();
  else location.hash='/'+page;
}
function reading(){
  document.body.classList.toggle('large',large);
  $('reading-mode').setAttribute('aria-pressed',String(large));
}
$('reading-mode').onclick=()=>{large=!large;remember('large',large);reading();};
reading();

function home(){
  const today=clock.day;
  const tomorrow=plus(today,1);
  const early=clock.time<closing && available(today).length;
  const featured=early?today:tomorrow;
  const upcoming=[];
  for(let day=plus(featured,1);day<=end && upcoming.length<4 && covered(day);day=plus(day,1)){
    if(available(day).length) upcoming.push(day);
  }
  const title=!covered(featured)?'Date non disponibili':available(featured).length?
    (early?'Ritiro di oggi':'Prepara per domani'):(early?'Oggi':'Domani')+' nessun ritiro';
  app.innerHTML=`<section class="eco-hero"><div class="hero-copy">
    <time datetime="${featured}">${icon('CalendarDays')} ${dateLabel(featured)}</time>
    <h1>${title}</h1>
    <div class="materials">${pills(available(featured))}</div>
    <p>${available(featured).length?(previousEvening?(early?'Esponi entro le '+closing+'.':'Esponi dalle '+opening+' alle '+closing+' di domani.'):'Esponi '+(early?'oggi':'domani')+' dalle 02:00 alle 09:00.'):upcoming.length?'Prossimo ritiro '+dateText(upcoming[0])+'.':'Consulta il calendario comunale.'}</p>
  </div></section>
  ${mascali?'<p class="booking-note">Schema settimanale Ecolandia. Verifica le variazioni per le festività.'+(available(featured).includes('PANNOLINI')?' Pannolini in un sacco separato accanto al contenitore.':'')+'</p>':''}
  ${zone?'<p class="booking-note">Pannolini, sfalci e ingombranti richiedono la prenotazione. '+external(source,'Servizi Aprica')+'</p>':''}
  <div class="eco-shortcuts">${[['calendario','Tutte le date'],['guida','Dove lo butto?']].map(([page,sub])=>`
    <button data-page="${page}"><span class="shortcut-icon">${icon(pages[page][1])}</span><span>${pages[page][0]}<small>${sub}</small></span>${icon('ChevronRight')}</button>`).join('')}</div>
  <div class="eco-columns"><section class="eco-upcoming"><h2 class="eco-section-title">Prossimi ritiri</h2>
  ${upcoming.length?`<ol>${upcoming.map(day=>`<li><button data-day="${day}">
  <time class="date-tile" datetime="${day}"><strong>${Number(day.slice(-2))}</strong>${dateText(day,{month:'short'})}</time>
  <span class="evening"><b>${dateText(day,{weekday:'long'})}</b><span>${windowText}${note(day)}</span></span>
  <span class="materials">${materials(day)}</span></button></li>`).join('')}</ol>`:'<p>Le date disponibili terminano il 31 dicembre 2027.</p>'}
  </section><aside class="eco-tools"><section class="eco-reminder">
  <div class="eco-prompt"><span>${icon('Bell')}</span><div><h2>Promemoria serali</h2>
  <p>Scegli quando ricordarti di preparare i rifiuti la sera prima del ritiro.</p></div></div>
  <div class="reminder-panel"><label>Ora di Roma <input type="time" required id="hour" value="20:00"></label>
  <label class="diapers"><input id="diapers" type="checkbox"> Includi pannolini e pannoloni nei promemoria e nel file .ics</label>
  ${zone?`<small>Seleziona solo i servizi prenotati. L’app non prenota il ritiro.</small>
    <label class="diapers"><input id="VERDE" type="checkbox"> Sfalci e potature</label>
    <label class="diapers"><input id="INGOMBRANTI" type="checkbox"> Ingombranti e RAEE</label>`:''}
  ${reminderPanel()}<label>Ritiri <select id="year"><option>2026</option><option>2027</option></select></label>
  <button id="export">${icon('CalendarDays')} Aggiungi al calendario</button>
  <p id="status" role="status"></p><small>Importa il file .ics una sola volta. È una copia con le tue correzioni. Gli avvisi dipendono dall’app calendario.</small></div></section>
  <section class="panel"><h2>${zone?place:place+' · Zona unica'}</h2><p>${zone?'Controlla la tua via nell’elenco sul retro del PDF Aprica.':'Utenze domestiche, città e frazioni.'} Verifica gli avvisi per festività e variazioni.</p>
  ${external(monthURL(clamp(featured)),mascali?'Calendario Ecolandia (PDF)':zone?'Calendario Aprica (PDF)':'Calendario del Comune')}</section></aside></div>`;
  const unified = window.EcoCalendar?.canChoose?.() || window.webkit?.messageHandlers?.cityEdits;
  if(route()!=='promemoria' && (unified || document.querySelector('#eco-cities') || document.querySelector('meta[name=city-center]'))){
    app.querySelector('.eco-reminder').remove();
    return;
  }
  if(route()==='promemoria'){
    const form=app.querySelector('.eco-reminder');
    app.innerHTML='<section id="town-reminders"><h1>Promemoria</h1></section>';
    $('town-reminders').append(form);
    if(location.protocol==='file:' && unified){
      document.body.classList.add('reminders-only');
    }
  }
  if(!window.EcoCalendar && !window.webkit?.messageHandlers?.reminders){
    app.querySelector('.eco-prompt p').textContent='Crea un file da importare nel tuo calendario. Gli avvisi dipendono dalle sue impostazioni.';
  }
  $('hour').value=stored(key+'time')||'20:00';
  $('hour').onchange=()=>{if($('hour').validity.valid)remember('time',$('hour').value);};
  $('year').value=clamp(tomorrow).slice(0,4);
  attachReminders(cal);
  $('export').onclick=()=>{
    if(!$('hour').reportValidity())return;
    const time=$('hour').value,year=$('year').value;
    remember('time',time);
    const list=reminderEvents(cal,year+'-01-01',year+'-12-31',time);
    if(!list.length){$('status').textContent='Nessun avviso futuro per questo anno e orario.';return;}
    const data=ics(list);
    const native=window.webkit?.messageHandlers?.calendar;
    if(native)native.postMessage(data);
    else if(window.EcoCalendar)window.EcoCalendar.share(data);
    else {
      const a=document.createElement('a');
      a.href=URL.createObjectURL(new Blob([data],{type:'text/calendar;charset=utf-8'}));
      a.download='Eco-'+town+'-'+year+'.ics';
      a.click();
      window.dispatchEvent(new CustomEvent('eco-export',{detail:{time,year}}));
      setTimeout(()=>URL.revokeObjectURL(a.href),30000);
    }
    $('status').textContent=`${list.length} avvisi nel file. Primo ritiro del ${readable(list[0].day)}.`;
  };
}

function exposure(day){
  const startDay=previousEvening?plus(day,-1):day;
  const from=opening;
  return `<span class="window">Esponi <time datetime="${startDay}T${from}">${dateText(startDay)} dalle ${from}</time> fino alle <time datetime="${day}T${closing}">${closing}${previousEvening?' del '+dateText(day,{day:'numeric',month:'long'}):''}</time></span>`;
}

function calendar(focus=false){
  const first=selected.slice(0,8)+'01';
  const prev=plus(first,-1);
  const next=plus(first,32).slice(0,8)+'01';
  let cells='';
  for(let i=0;i<(new Date(first).getUTCDay()+6)%7;i++)cells+='<span></span>';
  for(let d=first;d<next;d=plus(d,1)){
    const label=dateLabel(d)+' · '+(names(available(d))||'Nessun ritiro');
    cells+=`<button data-day="${d}" aria-label="${label}" aria-pressed="${d===selected}" ${d===clock.day?'aria-current="date"':''}>
      <strong>${Number(d.slice(-2))}${cal.has(d)?' *':''}</strong><span>${pills(available(d),true)}</span></button>`;
  }
  app.innerHTML=`<section class="month"><h1>Calendario dei ritiri</h1>
  <p>Giorni di raccolta · ${mascali?'Esponi dalle 22:00 della sera prima alle 04:00. Schema settimanale, verifica le festività.':zone?'Esponi dalle 21 della sera prima alle 06. Pannolini, sfalci e ingombranti su prenotazione.':'Esponi dalle 02:00 alle 09:00'}</p>
  <div class="switch"><button data-day="${prev}" aria-label="Mese precedente" ${covered(prev)?'':'disabled'}>${icon('ChevronLeft')}</button>
  <h2>${dateText(first,{month:'long',year:'numeric'})}</h2><button data-day="${next}" aria-label="Mese successivo" ${covered(next)?'':'disabled'}>${icon('ChevronRight')}</button></div>
  <div class="selection" aria-live="polite"><div><b>${available(selected).length?'Ritiro di ':''}<time datetime="${selected}">${dateLabel(selected)}</time></b>
  ${available(selected).length?exposure(selected):''}<div class="materials">${materials(selected)}</div></div>
  <div class="actions">${selected!==clock.day && covered(clock.day)?'<button id="today">Torna a oggi</button>':''}<button id="edit">Correggi</button></div></div>
  <div class="grid">${['Lun','Mar','Mer','Gio','Ven','Sab','Dom'].map(d=>'<b>'+d+'</b>').join('')}${cells}</div>
  <div class="actions">${external(monthURL(selected),mascali?'Calendario Ecolandia (PDF)':zone?'Calendario Aprica (PDF)':'Confronta con il Comune')}</div></section>
  <dialog id="editor" aria-labelledby="edit-title"><h2 id="edit-title">Ritiro del ${readable(selected)}</h2>
  <p>Seleziona i materiali o deseleziona tutto per annullare il ritiro solo sul tuo dispositivo.</p>
  ${Object.keys(types).map(id=>`<label><input type="checkbox" value="${id}" ${available(selected).includes(id)?'checked':''}>${pills([id])}</label>`).join('')}
  <div class="actions"><button id="cancel">Annulla</button>${cal.has(selected)?'<button id="reset">Ripristina</button>':''}<button id="save" class="primary">Salva</button></div>
  <p role="status" id="edit-error"></p></dialog>`;
  if(focus)app.querySelector('.grid [aria-pressed=true]').focus({preventScroll:true});
  if($('today'))$('today').onclick=()=>{selected=clock.day;calendar(true);};
  $('edit').onclick=()=>$('editor').showModal();
  $('cancel').onclick=()=>$('editor').close();
  function save(reset){
    try{
      if(reset) cal.reset(selected);
      else cal.save(selected,[...$('editor').querySelectorAll('input:checked')].map(e=>e.value));
    } catch { $('edit-error').textContent='Salvataggio non riuscito. Verifica lo spazio disponibile.';return; }
    $('editor').close();
    schedule(cal);
    calendar(true);
  }
  $('save').onclick=()=>save(false);
  if($('reset'))$('reset').onclick=()=>save(true);
  if(cal.has(selected)){
    const body=encodeURIComponent('Eco '+place+' · '+readable(selected)+' · '+(names(available(selected))||'Nessun ritiro'));
    app.querySelector('.selection').insertAdjacentHTML('beforeend',`<a href="mailto:eco@iteralabs.io?subject=Eco%20${encodeURIComponent(place)}%20-%20calendario&body=${body}">Segnala via email</a>`);
  }
}

function destination(id){
  if(mascali && id==='METALLO')id='PLASTICA';
  if(mascali && id==='ISOLA')return external(glossary,'Isola ecologica · via Carlino');
  if(mascali && id==='FARMACI')return external(glossary,'Contenitori presso le farmacie');
  if(zone && id==='METALLO')id='VETRO';
  if(!types[id] && id!=='SERVIZI')return external(source,'Verifica con il gestore');
  if(id==='SERVIZI')return external(booking,'Ritiro su prenotazione');
  const next=nextPickup(cal,id);
  const action=next
    ? `<button data-day="${next}" aria-label="${types[id][0]}, ritiro ${dateLabel(next)}. Apri calendario">${icon('CalendarDays')} ${dateLabel(next)} ${icon('ChevronRight')}</button>`
    : '<small>Nessuna prossima data disponibile</small>';
  return `<div class="destination">${pills([id])}${zone && ['PANNOLINI','VERDE','INGOMBRANTI'].includes(id)?'Su prenotazione':''}${action}</div>`;
}
function guide(){
  app.innerHTML=`<section class="guide"><h1>Guida alla raccolta</h1><h2>Dove lo butto?</h2><p>Cerca un oggetto o trascrivi i codici dell’imballaggio.</p>
  <section class="panel"><label for="guide-search">Nome dell’oggetto</label>
  <input type="search" id="guide-search" placeholder="Es. lattina, bottiglia, cartone…" maxlength="80">
  <div id="guide-examples" class="actions">${['Lattina','Bottiglia',zone?'Sfalci':'Tetra Pak','Pannolino'].map(q=>`<button>${q}</button>`).join('')}</div>
  <p id="guide-count" role="status"></p><div id="matches"></div></section>
  <section class="panel"><label for="label-text">Leggi l’etichetta</label>
  <p>Solo imballaggi vuoti e senza simboli di pericolo. Scrivi un componente per riga.</p>
  <textarea rows="3" maxlength="500" id="label-text" placeholder="Bottiglia PET 1&#10;Tappo HDPE 2"></textarea>
  <div class="actions" id="suggest"></div>
  <div class="actions" hidden><button id="label-scan">${icon('Camera')} Scansiona i codici</button></div>
  <div class="actions"><button id="verify" class="primary">Verifica i materiali</button></div>
  <div id="results" role="status"></div></section>
  <section class="panel browse"><h2>Raccolta a ${place}</h2>
  <p>${mascali?'Esponi dalle 22:00 della sera prima alle 04:00. Schema settimanale, plastica e alluminio insieme.':zone?'Esponi dalle 21 della sera prima alle 06. Vetro e metalli si raccolgono insieme.':'Esponi dalle 02 alle 09 del giorno di ritiro. Separa il vetro dai metalli.'}</p>
  ${[...Object.keys(types),...(mascali?['SERVIZI','FARMACI','ISOLA']:zone?[]:['SERVIZI'])].map(id=>{
    const examples=entries.filter(item=>item.type===id).map(item=>item.it);
    return `<details><summary>${id==='SERVIZI'?'Ritiro su prenotazione':id==='ISOLA'?'Isola ecologica':id==='FARMACI'?'Farmaci':pills([id])}</summary>
      <p>${examples.join(' · ')}</p>
      ${mascali&&id==='PANNOLINI'?'<p>Usa un sacco separato accanto al contenitore dell’organico.</p>':id==='PANNOLINI'&&!zone?'<p>Verifica i requisiti di accesso al servizio con il Comune.</p>':''}
      ${destination(id)}</details>`;
  }).join('')}</section>${external(glossary,mascali?'Guida Ecolandia (PDF)':zone?'Guida Aprica':'Glossario del Comune')}</section>`;
  const search=$('guide-search'), label=$('label-text');
  search.oninput=()=>{
    const rows=search.value.trim()?searchGuide(search.value):[];
    $('guide-count').textContent=!search.value.trim()?'':!rows.length?'Nessun risultato sicuro. Consulta il glossario del Comune.':
      rows.some(r=>r.approximate)?'Forse cercavi…':'';
    $('matches').innerHTML=rows.map(({type,it})=>`<div class="result">${it} ${destination(type)}</div>`).join('');
  };
  $('guide-examples').onclick=e=>{
    if(e.target.matches('button')){search.value=e.target.textContent;search.oninput();}
  };
  label.oninput=()=>{
    $('results').replaceChildren();$('suggest').replaceChildren();
    for(const option of suggestLabel(label.value,label.selectionStart)){
      const b=document.createElement('button');
      b.textContent=option.value+' · '+option.material;
      b.onclick=()=>{label.setRangeText(option.value,option.from,option.to,'end');label.focus();label.oninput();};
      $('suggest').append(b);
    }
  };
  label.onclick=label.oninput;
  $('verify').onclick=()=>{
    const parsed=parseLabel(label.value);
    const results=$('results');
    results.textContent=parsed.issue?'Non posso indicare una destinazione sicura. Controlla l’etichetta e il glossario comunale.':'';
    for(const {part,item} of parsed.parts||[]){
      const row=document.createElement('div');
      row.className='result';row.textContent=part;
      if(!item)row.append(' · Da verificare');
      else {
        const code=item.codes[0]||'';
        const id=/^(FE|ALU) /.test(code)?'METALLO':code.startsWith('C/PAP')?'CARTA':item.type;
        row.insertAdjacentHTML('beforeend',destination(id));
      }
      results.append(row);
    }
  };
  unmount=mountGuideCamera('it');
}

function info(){
  app.innerHTML=`<section class="guide"><h1>Eco ${place}</h1>
  ${mascali?`<section class="panel"><h2>Raccolta domestica a Mascali</h2>
  <p>Le date 2026 e 2027 seguono lo schema settimanale Ecolandia valido dal 1° luglio 2024. Controlla gli avvisi per festività, scioperi e variazioni stagionali. Esponi dalle 22:00 della sera precedente alle 04:00 del ritiro. La domenica non si ritira.</p>
  <p>Evita i sacchi neri. Usa sacchetti compostabili per l’organico e trasparenti per plastica e alluminio. Metti il vetro nel contenitore senza sacchetto. Pannolini, pannoloni, traverse e assorbenti vanno in sacchi separati accanto al contenitore nei giorni dell’organico.</p>
  <p>Isola ecologica in via Carlino. Per ingombranti, RAEE, plastica dura e sfalci contatta Ecolandia per la prenotazione. Numero verde 800 596 677.</p>
  ${external(source,'Ecolandia Mascali')} ${external(monthURL(),'Calendario e guida (PDF)')}</section>`:zone?`<section class="panel"><h2>Raccolta porta a porta</h2>
  <p>Date 2026 e 2027 dai calendari Aprica. Esponi tra le 21 della sera prima e le 06 del giorno indicato. Pannolini e pannoloni, sfalci e potature e ingombranti e RAEE sono su prenotazione. Numero verde 800 437678.</p>
  ${external(source,'Aprica')} ${external(monthURL('2026'),'PDF 2026')} ${external(monthURL('2027'),'PDF 2027')}</section>`:`
  <section class="panel"><h2>Raccolta domestica</h2><p>Usiamo le date del calendario comunale 2026 e 2027 per la zona unica, verificate il 23 dicembre 2026. Le date sono quelle del ritiro. Il promemoria serve a preparare i rifiuti la sera precedente. Per pannolini, pannoloni e traverse verifica le modalità di accesso al servizio.</p>
  <p>Date e indicazioni rielaborate da Itera Labs Srl a partire dai dati della Città di Acireale. Si applica la licenza ${external('https://creativecommons.org/licenses/by/4.0/deed.it','CC BY 4.0')} salvo eccezioni indicate nelle ${external('https://www.comune.acireale.ct.it/it/legal_notices','note legali del Comune')}.</p>
  <p>Prima delle feste controlla gli avvisi. Le modifiche del Comune non aggiornano automaticamente la copia offline o gli eventi già importati.</p>
  ${external(monthURL(clamp(clock.day)),'Calendario domestico')} ${external(booking,'Ritiro ingombranti')} ${external(glossary,'Glossario')}
  ${external('https://www.comune.acireale.ct.it/it/garbage-recycling-areas','Punti di raccolta')}
  ${external('https://www.comune.acireale.ct.it/it/garbage-calendar/11326','Utenze commerciali')}</section>`}
  <section class="panel"><h2>Privacy e assistenza</h2>
  <p>Calendario, ricerca e correzioni funzionano sul dispositivo. Nessun account o tracciamento. La fotocamera compare solo nei browser compatibili con IA locale e richiede il tuo consenso. Le immagini non vengono salvate o inviate. Il riconoscimento può sbagliare.</p>
  <p>Preferenze e modifiche sono locali. Se usi la posizione per scegliere il comune, le coordinate sono elaborate sul dispositivo senza salvataggio o invio a Itera Labs. Nelle app gli avvisi sono facoltativi e vengono programmati sul dispositivo. I file esportati contengono le correzioni e possono essere sincronizzati dall’app calendario. Solo se invii un’email riceviamo il testo e il tuo indirizzo. I collegamenti esterni e il primo caricamento web richiedono Internet e comportano la trasmissione dei dati tecnici di connessione.</p>
  <a href="mailto:eco@iteralabs.io?subject=Eco%20${encodeURIComponent(place)}">eco@iteralabs.io</a></section></section>`;
}
function render(){
  unmount?.();unmount=null;
  clock=localTime();
  const requested = location.protocol==='file:' && /^#\/ritiro\/(\d{4}-\d{2}-\d{2})$/.exec(location.hash)?.[1];
  if(requested){
    if(covered(requested) && !Number.isNaN(Date.parse(requested)) && plus(requested,0)===requested)selected=requested;
    location.replace('#/calendario');
    return;
  }
  const page=route()==='promemoria'?'promemoria':Object.hasOwn(pages,route())?route():'';
  for(const nav of document.querySelectorAll('nav')){
    nav.innerHTML=Object.entries(pages).map(([id,[text,img]])=>`<button data-page="${id}" ${page===id?'aria-current="page"':''}>${icon(img)} ${text}</button>`).join('');
  }
  ({'':home,promemoria:home,calendario:calendar,guida:guide,info})[page]();
  if(!storage)app.insertAdjacentHTML('afterbegin','<p>Le modifiche durano fino alla chiusura.</p>');
  window.scrollTo(0,0);
  app.focus({preventScroll:true});
}
document.addEventListener('click',event=>{
  const button=event.target.closest('button');
  if(!button)return;
  if(button.dataset.day){
    selected=button.dataset.day;
    if(route()==='calendario')calendar(true);else go('calendario');
  } else if(button.dataset.page!==undefined){
    if(button.dataset.page==='calendario')selected=clamp(localTime().day);
    go(button.dataset.page);
  }
});
function update(){
  const now=localTime();
  if(now.day!==clock.day || (now.time<closing)!==(clock.time<closing)){
    if(!$('editor')?.open && ['', 'calendario'].includes(route()))render();
  }
}
window.addEventListener('hashchange',render);
window.addEventListener('pageshow',update);
document.addEventListener('visibilitychange',update);
setInterval(update,30000);
if (window.EcoCalendar?.canChoose?.()) {
  const logo = $('home-logo-link');
  if(zone) {
    const title=document.createElement('span');
    const area=document.createElement('small');
    title.textContent='Roncadelle';
    area.textContent='Zona '+zone;
    title.append(area);
    logo.replaceChildren(logo.querySelector('img'),title);
  }
  const change=document.createElement('button');
  change.id='eco-change-town';
  change.textContent='Comune ⌄';
  change.setAttribute('aria-label','Cambia comune, ora '+place);
  change.onclick=()=>window.EcoCalendar.choose();
  const pin=document.createElement('button');
  pin.id='eco-star';
  window.refreshFavorite=()=>{
    const active=window.EcoCalendar.pinned();
    pin.textContent=active?'★':'☆';
    pin.setAttribute('aria-pressed',String(active));
    pin.setAttribute('aria-label',active?'Rimuovi '+place+' dai preferiti':'Aggiungi '+place+' ai preferiti');
  };
  pin.onclick=()=>{window.EcoCalendar.pin();window.refreshFavorite();};
  window.refreshFavorite();
  const bar=logo.parentElement;
  bar.classList.add('app-towns');
  logo.after(change,pin);
  let start;
  bar.ontouchstart=e=>{start=e.touches.length===1?e.touches[0]:null;};
  bar.ontouchend=e=>{
    if(!start)return;
    const dx=e.changedTouches[0].clientX-start.clientX;
    if(Math.abs(dx)>55 && Math.abs(dx)>2*Math.abs(e.changedTouches[0].clientY-start.clientY)){
      if(e.cancelable)e.preventDefault();
      window.EcoCalendar.cycle(dx<0);
    }
    start=null;
  };
  const bell=document.createElement('button');
  bell.textContent='Promemoria';
  bell.className='open-reminders';
  bell.onclick=()=>window.EcoCalendar.alerts();
  pin.after(bell);
  logo.setAttribute('aria-label',change.getAttribute('aria-label'));
  logo.onclick = e => { e.preventDefault(); window.EcoCalendar.choose(); };
}
schedule(cal);
render();
if(!document.querySelector('meta[name=city-center]') && document.querySelector('link[rel=manifest]') && navigator.serviceWorker){
  navigator.serviceWorker.register('./sw.js').catch(()=> {
    $('app-footer').insertAdjacentHTML('afterbegin','<p>Offline non disponibile in questo browser.</p>');
  });
}
