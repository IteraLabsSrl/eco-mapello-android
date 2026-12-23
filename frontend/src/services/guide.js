import { entries, locality } from './guideData.js';

export const words = text => text.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().match(/[a-z0-9]+/g) || [];
const index = entries.map(item => {
  // A "bottle without a cap" is not a way to dispose of the cap.
  const labels = [item.it.replace(/ senza .+$/, ''), item.en.replace(/,[^,]+ removed$/, ''), ...item.aliases].map(words);
  if (item.type === 'PILE') labels.push(['used','batteries']);
  return { item, labels, tokens: [...new Set(labels.flat())] };
});

// Optimal string alignment: a wrong, missing or extra letter, or two swapped letters, each cost 1.
export function distance(a, b) {
  const rows = Array.from({ length: a.length + 1 }, (_, i) => [i, ...Array(b.length).fill(0)]);
  for (let j = 1; j <= b.length; j++) rows[0][j] = j;
  for (let i = 1; i <= a.length; i++) {
    for (let j = 1; j <= b.length; j++) {
      const change = a[i - 1] === b[j - 1] ? 0 : 1;
      rows[i][j] = Math.min(rows[i - 1][j] + 1, rows[i][j - 1] + 1, rows[i - 1][j - 1] + change);
      if (i > 1 && j > 1 && a[i - 1] === b[j - 2] && a[i - 2] === b[j - 1]) rows[i][j] = Math.min(rows[i][j], rows[i - 2][j - 2] + 1);
    }
  }
  return rows[a.length][b.length];
}

// Keep qualifiers ("non", "sporco", "senza") and nouns, including the English word "can".
const fillers = new Set((
  'dove come si va vanno posso devo potrei ho butto buttare butta buttano getto getta gettare gettano ' +
  'metto mettere smaltisco smaltire smaltisce smaltiscono riciclo ricicla riciclare conferisco conferire ' +
  'cerca favore grazie vorrei sapere ' + locality + ' mi dite puoi dire quale bidone ' +
  'il lo la l le li gli i un uno una del dello della dell delle degli dei di d a al allo alla all alle agli ai ' +
  'da dal dalla dall dalle dai in nel nella nell nello nei nelle per e o su sul sulla con questo questa queste questi ' +
  'where how do does should could would may we you throw away put discard dispose recycle recycling ' +
  'of please my the these this those an to go goes is are and or search for'
).split(' '));

function guideTerms(query) {
  const tokens = words(query.slice(0, 80));
  // Preserve partial words during incremental search, e.g. "la" for "lattina".
  if (tokens.length === 1) return tokens;
  if (['how','where'].includes(tokens[0]) && tokens[1] === 'can') tokens.splice(1,1);
  return [...new Set(tokens.filter(t => !fillers.has(t)))];
}

// Prefixes while typing, plus common singular/plural endings. Never silently drop a query term.
function exact(term, token) {
  return token.startsWith(term) ||
    (term.length >= 5 && token.length === term.length && /[aeio]$/.test(term) &&
      /[aeio]$/.test(token) && term.slice(0,-1) === token.slice(0,-1));
}
function typo(term, token) {
  if (term.length < 4 || term.length > 32 || token.length < term.length - 1) return Infinity;
  // Short fragments must at least start with the correct pair of letters.
  if (term.length < 6 && term.slice(0,2) !== token.slice(0,2)) return Infinity;
  const best = Math.min(...[-1,0,1].map(n=>distance(term,token.slice(0,term.length+n))));
  return best <= (term.length < 8 ? 1 : 2) ? best : Infinity;
}

function match(terms, fuzzy) {
  const results = [];
  for (const {item, tokens, labels} of index) {
    const hits = new Set();
    let total = 0;
    for (const term of terms) {
      const prefixes = tokens.filter(token=>exact(term,token));
      if (prefixes.length) {
        prefixes.forEach(token=>hits.add(token));
        continue;
      }
      if (!fuzzy || total > 0) { total = Infinity; break; }
      const costs = tokens.map(token=>typo(term,token));
      const best = Math.min(...costs);
      if (!Number.isFinite(best)) { total = Infinity; break; }
      total += best;
      tokens.forEach((token,i)=>{ if (costs[i] === best) hits.add(token); });
    }
    if (Number.isFinite(total)) {
      // Prefer a complete phrase over an accidental combination across unrelated synonyms.
      const coherent = !total && labels.some(label => terms.every(term => label.some(t => exact(term, t))));
      results.push({...item, hits:[...hits], total, coherent});
    }
  }
  const fewest = Math.min(...results.map(result=>result.total));
  const preferPhrase = results.some(result => result.coherent);
  return results.filter(result => result.total === fewest && (!preferPhrase || result.coherent))
    .map(({total, coherent, ...result}) => ({...result, approximate:total > 0 || !coherent}));
}

export function searchGuide(query) {
  if (query.length > 80 || /[<>]/.test(query)) return [];
  const key = words(query).join(' ');
  const title = entries.find(item => [item.it, item.en].some(label => words(label).join(' ') === key));
  if (title) return [{ ...title, hits: words(query), approximate:false }];
  const terms = guideTerms(query);
  if (!terms.length || terms.length > 12) return [];
  const titleScore = item => terms.filter(t => [...words(item.it), ...words(item.en)].some(w => exact(t,w))).length;
  const matches = match(terms,false).sort((a,b) => titleScore(b) - titleScore(a));
  if (matches.length || terms.some(t=>['non','senza','not','without','no'].includes(t))) return matches;
  return match(terms,true);
}

// The model can only propose an existing name. It never writes an instruction or destination.
const names = new Map(entries.flatMap(item=>[item.it,item.en,...item.aliases,words(item.it)[0]])
  .map(label=>[words(label).join(' '),label]));
export function recognizedName(text) {
  if (typeof text !== 'string' || text.length > 80 || /[<>\n]/.test(text)) return null;
  return names.get(words(text).join(' ')) || null;
}
