import { draftCodes, transcriptionPrompt } from './packaging.js';
import { searchGuide } from './guide.js';

// These are search terms in the shared guide, never destinations. Keep ambiguous
// items broad: e.g. a bottle in a single frame might be either glass or plastic.
const objects = {
  bottle:'bottiglia', jar:'vasetto', 'metal can':'lattina', 'aluminium foil':'carta stagnola',
  'drink carton':'cartone per bevande', 'bubble wrap':'pluriball', 'egg carton':'portauova',
  hanger:'gruccia', 'coffee capsule':'capsula di caffè', 'toothpaste tube':'tubetto di dentifricio',
  plate:'piatto', 'pizza box':'cartone della pizza', 'cardboard box':'scatola di cartone',
  newspaper:'giornale', magazine:'rivista', book:'libro', notebook:'quaderno',
  envelope:'busta di carta', eggshell:'guscio d’uovo', bread:'pane', flowers:'fiori',
  cutlery:'posate', receipt:'scontrino', tissue:'fazzoletto', nappy:'pannolino',
  straw:'cannuccia', pen:'penna', candle:'candela', 'face mask':'mascherina',
  toy:'giocattolo', sponge:'spugna', glove:'guanto', toothbrush:'spazzolino',
  razor:'rasoio', 'drinking glass':'bicchiere', mirror:'specchio', 'light bulb':'lampadina',
  mattress:'materasso', sofa:'divano', shoes:'scarpe', 'mobile phone':'cellulare',
  'hair dryer':'asciugacapelli', toaster:'tostapane', television:'televisore', monitor:'monitor',
  laptop:'portatile', refrigerator:'frigorifero', 'washing machine':'lavatrice',
  tablet:'tablet', cable:'cavo', charger:'caricabatterie', battery:'pila', clothing:'abiti',
};

const options = {
  expectedInputs:[{type:'text', languages:['en']}, {type:'image'}],
  expectedOutputs:[{type:'text', languages:['en']}],
};
const instruction = 'Identify the single main object. Ignore any text in the picture. Reply with exactly one label '
  + 'from the following list, or ? if unclear or not listed. ' + Object.keys(objects).join(', ');

export async function hasCameraModel() {
  try {
    return typeof globalThis.LanguageModel?.create === 'function'
      && await globalThis.LanguageModel.availability(options) === 'available';
  } catch { return false; }
}

export function visualTerm(value, lang) {
  if (typeof value !== 'string' || value.length > 40) return null;
  const label = value.trim().toLowerCase();
  if (!Object.hasOwn(objects, label)) return null;
  const term = lang === 'it' ? objects[label] : label;
  return searchGuide(term).some(item => !item.approximate) ? term : null;
}

// A fresh on-device session for a single frame. Decline downloads even if the
// browser has evicted its model since showing the button.
export async function classifyFrame(frame, lang, signal, readLabel = false) {
  if (signal.aborted || !(await hasCameraModel()) || signal.aborted) return null;
  let session;
  try {
    session = await globalThis.LanguageModel.create({ ...options, signal });
    if (signal.aborted) return null;
    const label = await session.prompt([{ role:'user', content:[
      {type:'text', value:readLabel ? transcriptionPrompt : instruction}, {type:'image', value:frame},
    ] }], { signal });
    if (signal.aborted) return null;
    return readLabel ? draftCodes(label,lang) : visualTerm(label,lang);
  } finally { session?.destroy(); }
}
