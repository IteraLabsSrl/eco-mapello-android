export const company = 'Itera Labs Srl · Via Torquato Tasso 21, 95024 Acireale (CT) · P. IVA e C.F. 06206550870 · Registro Imprese del Sud Est Sicilia n. 06206550870 · REA CT-478169 · Capitale sociale € 10.000,00, versato € 2.500,00';
export function townLinks(it=true) {
  return `<div class="eco-town-links"><strong>${it?'Comuni serviti':'Supported towns'}</strong>
    <a href="/acireale">Acireale (CT)</a><a href="/mapello">Mapello (BG)</a>
    <a href="/mascali">Mascali (CT)</a><a href="/roncadelle">Roncadelle (BS)</a></div>`;
}
export function assistantLink(id, it=true) {
  return `<a class="eco-assistants" href="https://eco.iteralabs.io/assistenti/#${id}">${it?'Usa il calendario con l’IA':'Use the calendar with AI'} <span aria-hidden="true">↗</span></a>`;
}
