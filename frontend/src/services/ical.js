const names = {
  it: { ORGANICO:'Umido', CARTA:'Carta', VETRO:'Vetro', PLASTICA:'Sacco PLT', RSU:'Residuo' },
  en: { ORGANICO:'Organic', CARTA:'Paper', VETRO:'Glass', PLASTICA:'PLT bag', RSU:'General waste' }
};
const escapeText = text => text.replace(/[\\;,]/g, '\\$&').replace(/\r\n|\r|\n/g, '\\n');
const encoder = new TextEncoder();

// RFC 5545 counts bytes, including the space that continues a folded line.
export function fold(line) {
  let out = '', length = 0;
  for (const char of line) {
    const bytes = encoder.encode(char).length;
    if (length + bytes > 75) {
      out += '\r\n ';
      length = 1;
    }
    out += char;
    length += bytes;
  }
  return out;
}

export function buildCalendar(schedule, year, source, lang = 'it', now = new Date(), personal = () => false) {
  const rows = ['BEGIN:VCALENDAR','VERSION:2.0','PRODID:-//Itera Labs//Eco Mapello//'+lang.toUpperCase(),
    'CALSCALE:GREGORIAN','X-WR-CALNAME:Eco Mapello '+year];
  const stamp = now.toISOString().replace(/[-:]/g,'').split('.')[0] + 'Z';
  for (const pickup of Object.keys(schedule).sort()) {
    if (!pickup.startsWith(year + '-') || !schedule[pickup].length) continue;
    // These are civil dates, not instants in the user's time zone.
    const d = new Date(pickup + 'T00:00:00Z');
    d.setUTCDate(d.getUTCDate() - 1);
    const start = d.toISOString().slice(0,10).replaceAll('-','');
    const end = pickup.replaceAll('-','');
    const items = schedule[pickup].map(k => names[lang][k]).join(', ');
    const date = pickup.split('-').reverse().join('/');
    const detail = lang === 'it'
      ? 'Ritiro del ' + date + '. Esposizione consigliata dalle 20:00 della sera prima alle 05:30 del ritiro.'
      : 'Collection on ' + date + '. Suggested set-out time from 20:00 the evening before to 05:30 on collection day.';
    const attribution = personal(pickup)
      ? (lang === 'it' ? 'Correzione personale' : 'Personal correction')
      : (lang === 'it' ? 'Fonte: Silea ' : 'Source: Silea ')+year+' · '+source;
    rows.push('BEGIN:VEVENT', 'UID:mapello-'+end+'@eco.iteralabs.io','DTSTAMP:'+stamp,
      'DTSTART;VALUE=DATE:'+start,'DTEND;VALUE=DATE:'+end,'TRANSP:TRANSPARENT',
      'SUMMARY:'+escapeText((lang==='it' ? 'Da esporre · ' : 'Set out · ')+items),
      'DESCRIPTION:'+escapeText(detail+'\n'+attribution),
      'END:VEVENT');
  }
  rows.push('END:VCALENDAR','');
  return rows.map(fold).join('\r\n');
}

// Use a UTC instant for the preceding evening, including when Rome observes summer time.
export function setOutTime(pickup, hour = 20, minute = 0) {
  const start = new Date(pickup+'T12:00:00Z');
  start.setUTCDate(start.getUTCDate()-1);
  const romeHour = new Intl.DateTimeFormat('en-GB', { timeZone:'Europe/Rome', hour:'2-digit', hourCycle:'h23' });
  start.setUTCHours(hour - (Number(romeHour.format(start)) - 12), minute);
  return start;
}

export function buildPersonalReminder(pickup, materials, lang = 'it', now = new Date()) {
  if (!materials.length) throw Error('A reminder needs a pickup');
  const start = setOutTime(pickup);
  const stamp = d => d.toISOString().replace(/[-:]/g,'').split('.')[0] + 'Z';
  const title = escapeText((lang==='it' ? 'Da esporre · ' : 'Set out · ') + materials.map(id=>names[lang][id]).join(', '));
  return ['BEGIN:VCALENDAR','VERSION:2.0','PRODID:-//Itera Labs//Eco Mapello//'+lang.toUpperCase(),
    'BEGIN:VEVENT','UID:mapello-personal-'+pickup+'@eco.iteralabs.io','DTSTAMP:'+stamp(now),
    'DTSTART:'+stamp(start),'DURATION:PT15M','TRANSP:TRANSPARENT','SUMMARY:'+title,
    'DESCRIPTION:Eco Mapello · '+(lang==='it'?'Correzione personale · Ritiro del ':'Personal correction · Collection on ')+pickup.split('-').reverse().join('/'),
    'BEGIN:VALARM','ACTION:DISPLAY','TRIGGER:PT0S','DESCRIPTION:'+title,'END:VALARM',
    'END:VEVENT','END:VCALENDAR',''].map(fold).join('\r\n');
}
