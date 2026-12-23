import '../../../cities/mascali/theme.css';
import schedule from '../../../cities/mascali/mascali.json' with {type:'json'};
export const town='mascali',zone='',place='Mascali';
export const types={
  ORGANICO:['Organico','Leaf'], VETRO:['Vetro','GlassWater'], PLASTICA:['Plastica e alluminio','Milk'],
  CARTA:['Carta e cartone','Newspaper'], RSU:['Secco residuo','Trash2'], PANNOLINI:['Pannolini e pannoloni','Baby']
};
export const source='https://ecolandiasrl.it/comune-di-mascali/';
export const monthURL=()=>'https://ecolandiasrl.it/wp-content/uploads/2025/07/a4-2024-Mascali-5.pdf';
export {schedule};
