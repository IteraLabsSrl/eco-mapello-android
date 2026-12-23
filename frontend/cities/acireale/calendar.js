import { fold, setOutTime } from '../../src/services/ical.js';
import { correctionStore } from '../../src/services/correctionStore.js';
import {schedule, zone, place, town, source, types, monthURL} from './town.js';
export {source, types, monthURL};
export const opening = zone?'21:00':town==='mascali'?'22:00':'02:00';
export const closing = zone?'06:00':town==='mascali'?'04:00':'09:00';
export const previousEvening=opening>closing;
export const windowText=opening+'–'+closing;
export const profile = {key:town+'.personal-corrections',materials:new Set(Object.keys(types))};
export const personal = storage => correctionStore(profile).createPersonalCalendar(schedule,storage);
export const start = '2026-01-01', end = '2027-12-31';
export const covered = day => day>=start && day<=end;
export const iso = date => date.toISOString().slice(0,10);
export const plus = (day,n) => iso(new Date(Date.parse(day)+n*86400000));
export const dateText = (day,options={weekday:'long',day:'numeric',month:'long'}) =>
  new Date(day).toLocaleDateString('it-IT',{timeZone:'UTC',...options});
export const names = ids => ids.map(key=>types[key][0]).join(' e ');
export function localTime(now=new Date()){
  const fmt = new Intl.DateTimeFormat('sv-SE',{timeZone:'Europe/Rome',hourCycle:'h23',
    year:'numeric',month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit'});
  const p = Object.fromEntries(fmt.formatToParts(now).map(({type,value})=>[type,value]));
  return {day:p.year+'-'+p.month+'-'+p.day,time:p.hour+':'+p.minute};
}
// Compare the local closing time in Rome, including on DST days.
export function nextPickup(cal, id, clock=localTime()){
  const first = clock.time<closing ? clock.day : plus(clock.day,1);
  for(let day=first;covered(day);day=plus(day,1)){
    if(cal.materials(day).includes(id))return day;
  }
  return null;
}
export function events(cal, first, last, time, now=new Date(), includeDiapers=true, booked={}){
  const [hour,minute] = time.split(':').map(Number);
  if(!/^([01]\d|2[0-3]):[0-5]\d$/.test(time)) throw Error('Orario non valido');
  const list=[];
  for(let day=first;day<=last && covered(day);day=plus(day,1)){
    const items=cal.materials(day).filter(id=>(includeDiapers || id!=='PANNOLINI') && booked[id]!==false);
    if(!items.length) continue;
    const when=setOutTime(day,hour,minute);
    if(when<=now) continue;
    list.push({day,when,title:'Prepara per domani · '+names(items),note:place+' · '+dateText(day)+
      ' · Esposizione '+windowText+(cal.has(day)?' · Correzione personale':'')});
  }
  return list;
}
const stamp = date=>date.toISOString().split('.')[0].replace(/[-:]/g,'')+'Z';
export function ics(list,now=new Date()){
  const rows=['BEGIN:VCALENDAR','VERSION:2.0','PRODID:-//Itera Labs//Eco '+place+'//IT','CALSCALE:GREGORIAN','X-WR-CALNAME:Eco '+place];
  for(const {day,when,title,note} of list){
    rows.push('BEGIN:VEVENT','UID:'+town+'-'+day+'@eco.iteralabs.io','DTSTAMP:'+stamp(now),
      'DTSTART:'+stamp(when),'DURATION:PT15M','TRANSP:TRANSPARENT','SUMMARY:'+title,
      'DESCRIPTION:'+note+(zone?' · Fonte Aprica':town==='mascali'?' · Schema settimanale Ecolandia, verifica le variazioni':' · Dati della Città di Acireale rielaborati da Itera Labs Srl · CC BY 4.0 https://creativecommons.org/licenses/by/4.0/'),'URL:'+monthURL(day),'BEGIN:VALARM','TRIGGER:PT0S','ACTION:DISPLAY',
      'DESCRIPTION:'+title,'END:VALARM','END:VEVENT');
  }
  return [...rows,'END:VCALENDAR',''].map(fold).join('\r\n');
}
