export const locality = 'acireale';
// Deliberately independent of the Mapello dictionary. Each group uses the
// domestic collection names from calendar 11325. No material inferred from colour.
const groups = {
  ORGANICO: [
    'Avanzi di cibo|cucina|scarti alimentari|alimenti scaduti senza imballaggio|pane|pasta|riso|pesce|carne',
    'Bucce di frutta e verdura|ortaggi|mela|banana|arancia|limone|scorze|patate',
    'Gusci d’uovo|uova', 'Fondi di caffè|caffe macinato|filtri di tè|bustine di tè',
    'Fiori recisi|piante domestiche', 'Cenere spenta|camino', 'Lettiera per piccoli animali|escrementi',
  ],
  CARTA: [
    'Scatola di cartone pulita|imballaggio di cartone|scatolone|cartoncino|confezione di carta|portauova di cartone',
    'Giornale|quotidiano|rivista|volantino|dépliant|pieghevole|fumetto',
    'Foglio di carta|busta di carta|sacchetto di carta|quaderno|carta da pacchi',
    'Cartone per bevande vuoto|tetrapak|tetra pak|cartone del latte|cartone del succo|brick|brik',
  ],
  METALLO: [
    'Lattina di alluminio|bibita|birra|alu', 'Scatoletta di metallo|tonno|latta|acciaio|barattolo di metallo|pelati',
    'Vaschetta di alluminio|contenitore in alluminio', 'Tappo metallico per bibite|tappo a corona',
  ],
  VETRO: ['Bottiglia di vetro|vino|birra in vetro', 'Vasetto di vetro|barattolo di vetro|marmellata|conserve'],
  PLASTICA: [
    'Bottiglia di plastica|acqua in plastica|pet', 'Flacone di plastica vuoto|shampoo|detergente|detersivo',
    'Imballaggio di plastica|busta di plastica|pellicola|sacchetto di plastica|vaschetta di plastica|blister vuoto',
    'Vasetto di yogurt di plastica|yogurt', 'Tappo di plastica',
  ],
  RSU: ['CD|disco ottico|dvd', 'Gruccia|appendiabiti', 'Materiali non separabili|secco residuo|indifferenziato'],
  PANNOLINI: ['Pannolino|pannolone|traversa|pannoloni|pannolini|traverse'],
  SERVIZI: ['Ingombranti|armadio|divano|materasso|sedia|poltrona|tavolo|mobili|letto',
    'Elettrodomestici|frigorifero|lavatrice|televisore|raee|forno|lavastoviglie'],
};
export const entries = Object.entries(groups).flatMap(([type, rows]) => rows.map(row => {
  const [it, ...aliases] = row.split('|');
  return { type, it, en:it, aliases };
}));
