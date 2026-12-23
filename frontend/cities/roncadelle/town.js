import './../../../cities/roncadelle/theme.css';
import first from '../../../cities/roncadelle/ron1.json' with {type:'json'};
import second from '../../../cities/roncadelle/ron2.json' with {type:'json'};
export const zone = document.body.dataset.zone;
export const town = 'ron'+zone;
export const place = 'Roncadelle · Zona '+zone;
export const schedule = zone==='1'?first:second;
export const source = 'https://www.apricaspa.it/it/roncadelle/servizi/raccolta-differenziata';
export const types = {
  ORGANICO:['Organico','Leaf'], VETRO:['Vetro e metalli','GlassWater'], PLASTICA:['Imballaggi in plastica','Milk'],
  CARTA:['Carta e cartone','Newspaper'], RSU:['Indifferenziato','Trash2'], VERDE:['Sfalci e potature','Leaf'],
  INGOMBRANTI:['Ingombranti e RAEE','Monitor'], PANNOLINI:['Pannolini e pannoloni','Baby']
};
export const monthURL = day => 'https://content.apricaspa.it/sites/default/files/'+(day.startsWith('2027')?
  '2026-12/roncadelle-zona-'+zone+'-calendario-rd-2027.pdf':'2024-06/roncadelle-calendario-rd-zona'+zone+'.pdf');
