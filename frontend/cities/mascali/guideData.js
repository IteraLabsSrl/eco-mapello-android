// Household guide, Ecolandia Mascali, page 2. Keep local exceptions separate.
export const locality='mascali';
const groups={
  ORGANICO:['Avanzi di cibo|pane|pasta|riso|cucina|scarti di cibo','Frutta e verdura|bucce|banana|limone|arancia|ortaggi',
    'Fondi di caffè|filtri di tè','Gusci di uova|gusci di molluschi','Fiori recisi|piccole potature',
    'Lettiera biodegradabile','Tappo di sughero','Cartone della pizza sporco di cibo|cartone pizza unto','Carta da cucina unta|scottex sporco','Stuzzicadenti|capelli'],
  CARTA:['Cartone della pizza pulito|cartone pizza pulito','Giornali e riviste|quotidiano|libri|quaderni|fogli',
    'Cartone per bevande|tetra pak|tetrapak|brick|cartone del latte|brik','Scatola di cartone|imballaggio di cartone|cartoncino|portauova',
    'Sacchetto di carta|carta del pane|busta di carta|carta da pacchi'],
  PLASTICA:['Lattina di alluminio|lattine|birra|alu','Barattolo di latta|scatoletta di tonno|pelati|acciaio|banda stagnata',
    'Tappo metallico|tappo a corona','Foglio di alluminio pulito|carta stagnola','Bottiglia di plastica|acqua in plastica|pet',
    'Flacone di plastica vuoto|shampoo|detersivo','Busta di plastica|sacchetto di plastica|shopper|pellicola alimentare',
    'Vasetto di yogurt di plastica|yogurt','Vaschetta di plastica|imballaggio di plastica','Piatto di plastica|bicchiere di plastica'],
  VETRO:['Bottiglia di vetro|vino|birra in vetro','Vasetto di vetro|barattolo di vetro|marmellata|conserve','Flacone di profumo in vetro'],
  RSU:['Scontrino|carta termica','Ceramica|porcellana|piatto rotto|tazza rotta','Specchio|cristallo|pyrex',
    'Lettiera sintetica','Penna|pennarello|matita','Carta da forno|carta oleata|carta carbone|carta adesiva',
    'Spazzolino|spugna|mozzicone','CD|dvd|disco ottico','Mascherina|guanti monouso','Sacchetto aspirapolvere'],
  PANNOLINI:['Pannolino|pannolone|pannoloni|pannolini|traversa|traverse|assorbente'],
  SERVIZI:['Ingombranti|divano|mobili|materasso|armadio','Elettrodomestici|frigorifero|lavatrice|televisore|raee','Plastica dura','Sfalci|foglie|erba|prato'],
  ISOLA:['Pile esauste|batterie portatili','Olio vegetale esausto|olio da cucina','Lampadina|neon','Indumenti usati|abiti|vestiti','Toner usato'],
  FARMACI:['Farmaco scaduto|medicinali|medicine scadute']
};
export const entries=Object.entries(groups).flatMap(([type,rows])=>rows.map(row=>{
  const [it,...aliases]=row.split('|');
  return {type,it,en:it,aliases};
}));
