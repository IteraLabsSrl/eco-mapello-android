import schedule from '../../../cities/acireale/schedule.json' with {type:'json'};
export const types = {
  ORGANICO:['Organico','Leaf'], VETRO:['Vetro','GlassWater'], PLASTICA:['Plastica','Milk'],
  METALLO:['Metallo','Cylinder'], CARTA:['Carta e cartone','Newspaper'],
  RSU:['Secco residuo','Trash2'], PANNOLINI:['Pannolini e pannoloni','Baby']
};
export const monthURL = day => source+'?year='+day.slice(0,4)+'&month='+Number(day.slice(5,7));
export const source = 'https://www.comune.acireale.ct.it/it/garbage-calendar/11325';
export {schedule};
export const town='acireale',zone='',place='Acireale';
