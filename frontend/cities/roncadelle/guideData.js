export const locality = 'roncadelle';
const groups = {
  ORGANICO:['Scarti di cucina|avanzi di cibo|bucce|frutta|verdura|fondi di caffè|pane'],
  CARTA:['Scatola di cartone|scatolone|cartoncino|imballaggio di carta','Giornali|giornale|rivista|foglio|quaderno|carta'],
  VETRO:['Bottiglia di vetro|barattolo di vetro|vasetto di vetro','Lattina|lattina di alluminio|barattolo di metallo|scatoletta|latta|acciaio'],
  PLASTICA:['Bottiglia di plastica|acqua in plastica|bottiglia pet','Flacone di plastica|tappo di plastica|vasetto di yogurt di plastica'],
  PANNOLINI:['Pannolino|pannolone|pannolini|pannoloni'],
  VERDE:['Sfalci|erba tagliata|potature|rami|prato'],
  INGOMBRANTI:['Ingombranti|armadio|divano|materasso|mobili','RAEE|elettrodomestici|frigorifero|lavatrice|televisore'],
  RSU:['Indifferenziato|rifiuto residuo|secco non riciclabile']
};
export const entries = Object.entries(groups).flatMap(([type, rows])=>rows.map(row=>{
  const [it,...aliases]=row.split('|');
  return {type,it,en:it,aliases};
}));
