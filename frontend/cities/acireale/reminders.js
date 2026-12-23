import { events, start, end } from './calendar.js';

import {town,zone} from './town.js';
const key=town+'.alerts';
const booked = {};
if(zone)for(const id of ['VERDE','INGOMBRANTI']){
  booked[id]=false;
  try { booked[id]=localStorage.getItem(town+'.'+id)==='true'; } catch {}
}
const ios=window.webkit?.messageHandlers?.reminders;
const android=window.EcoCalendar;
const native=location.protocol==='file:' && (ios || android?.reminders);
const limit = window.webkit?.messageHandlers?.cityEdits ? 10 : 56;
let includeDiapers=!zone;
try { includeDiapers=(localStorage.getItem(town+'.diapers')??String(!zone))==='true'; } catch { /* Session only */ }
export function reminderEvents(cal,first,last,time){
  return events(cal,first,last,time,new Date(),includeDiapers,booked);
}
let status='';
let enabled=false;
let busy=false;
let current='';
try { current=localStorage.getItem(key)||'';enabled=!!current; } catch { /* Optional storage */ }

export function reminderPanel(){
  if(!native)return '';
  return `<div id="alerts"><button id="activate" type="button"></button>
    <button id="disable" type="button">Disattiva</button>
    <p id="alert-status" role="status"></p>
    <small>Avvisi locali per i prossimi ${limit} ritiri al massimo. Riapri l’app per rinnovarli. Il sistema può ritardarli.</small></div>`;
}
function draw(){
  const target=document.getElementById('alerts');
  if(!target)return;
  const activate=target.querySelector('#activate');
  activate.textContent=enabled?'Aggiorna orario':'Attiva notifiche';
  activate.disabled=busy;
  target.querySelector('#disable').hidden=!enabled;
  target.querySelector('#disable').disabled=busy;
  target.querySelector('#alert-status').textContent=status;
}
// A native editor can stay above the same calendar. Reload its preferences before
// rescheduling after a correction in the underlying view.
function refreshPreferences(){
  try {
    current=localStorage.getItem(key)||'';
    enabled=!!current;
    includeDiapers=(localStorage.getItem(town+'.diapers')??String(!zone))==='true';
    for(const id of Object.keys(booked))booked[id]=localStorage.getItem(town+'.'+id)==='true';
  } catch {}
}
let refreshAgain=false;
export function schedule(cal,time=current,manual=false){
  const changes = JSON.stringify(cal.entries());
  window.webkit?.messageHandlers?.cityEdits?.postMessage(changes);
  android?.cityEdits?.(changes);
  if(busy){refreshAgain=true;return;}
  if(native && !manual){refreshPreferences();time=current;}
  if(!native || (!time&&!manual))return;
  const plan=time?reminderEvents(cal,start,end,time):[];
  const list=plan.slice(0,limit);
  const items=plan.map(({day,when,title,note})=>({day,at:when.getTime(),title,note}));
  busy=true;
  status='Aggiornamento…';
  draw();
  const pending=setTimeout(()=>{
    status='In attesa del sistema. Se compare la richiesta, scegli se consentire le notifiche. Se non risponde, controlla i permessi e riapri l’app.';
    draw();
  },12000);
  window.ecoReminderResult=(ok)=>{
    clearTimeout(pending);
    busy=false;
    if(ok){
      enabled=!!items.length;
      current=enabled?time:'';
      try {
        if(enabled)localStorage.setItem(key,time);
        else localStorage.removeItem(key);
      } catch { /* Native queue remains available */ }
    }
    status=!ok?'Aggiornamento non riuscito. Controlla i permessi e i promemoria già programmati.':
      enabled?'Avvisi alle '+time+' per i ritiri fino al '+list.at(-1).day.split('-').reverse().join('/')+'.':
      time?'Nessun ritiro futuro.':'Avvisi disattivati.';
    draw();
    if(refreshAgain){refreshAgain=false;schedule(cal);}
  };
  if(ios)ios.postMessage({items,manual});
  else android.reminders(JSON.stringify(items),manual);
}
export function attachReminders(cal){
  const diapers=document.getElementById('diapers');
  diapers.checked=includeDiapers;
  diapers.onchange=()=>{
    includeDiapers=diapers.checked;
    try { localStorage.setItem(town+'.diapers',String(includeDiapers)); } catch { /* Session only */ }
    schedule(cal);
  };
  for(const id of Object.keys(booked)){
    const input=document.getElementById(id);
    input.checked=booked[id];
    input.onchange=()=>{
      booked[id]=input.checked;
      try{localStorage.setItem(town+'.'+id,String(input.checked));}catch{}
      schedule(cal);
    };
  }
  if(!native)return;
  const hour=document.getElementById('hour');
  if(current)hour.value=current;
  document.getElementById('activate').onclick=()=>{
    if(hour.reportValidity())schedule(cal,hour.value,true);
  };
  document.getElementById('disable').onclick=()=>schedule(cal,'',true);
  draw();
}
