import {
  ArrowRight, ArrowUpRight, Baby, Cylinder, Bell, BellRing, BookOpen, CalendarDays, Camera, Check,
  ChevronDown, ChevronLeft, ChevronRight, ChevronUp, Clock3, Coffee, Download,
  ExternalLink, FileText, GlassWater, Globe, Home, Info, Leaf, MapPin, Milk, Monitor, Moon,
  Newspaper, Plus, Recycle, RefreshCw, Search, Smartphone, Tag, Trash2, X
} from 'lucide';

const icons = {
  baby: Baby, cylinder: Cylinder, search: Search, refreshcw: RefreshCw, arrowright: ArrowRight, arrowupright: ArrowUpRight, bell: Bell, bellring: BellRing,
  bookopen: BookOpen, calendardays: CalendarDays, camera: Camera, check: Check,
  chevrondown: ChevronDown, chevronleft: ChevronLeft, chevronright: ChevronRight,
  chevronup: ChevronUp, clock3: Clock3, coffee: Coffee, download: Download,
  externallink: ExternalLink, filetext: FileText, glasswater: GlassWater, globe: Globe,
  home: Home, info: Info, leaf: Leaf, mappin: MapPin, monitor: Monitor, moon: Moon, milk: Milk, newspaper: Newspaper, plus: Plus,
  recycle: Recycle, smartphone: Smartphone, tag: Tag, trash2: Trash2, x: X
};

export const formatDate = (date) => `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;

export const getDayName = (date, lang) => date.toLocaleDateString(lang, { weekday: 'long' });

export function createIconHTML(name, classes = '') {
  const icon = icons[name.replaceAll('-', '').toLowerCase()];
  if (!icon) return '';

  const paths = icon.map(([tag, attributes]) => {
    const markup = Object.entries(attributes).map(([key, value]) => `${key}="${value}"`).join(' ');
    return `<${tag} ${markup}></${tag}>`;
  }).join('');
  return `<svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" class="${classes}" aria-hidden="true">${paths}</svg>`;
}

// A selected evening points to the following day's official collection calendar.
export function pickupYear(month, evening) {
  return evening == null ? month.getFullYear()
    : new Date(month.getFullYear(), month.getMonth(), evening + 1, 12).getFullYear();
}

export function inMapello(now) {
  const parts = new Intl.DateTimeFormat('en-CA', {
    year: 'numeric', month: 'numeric', day: 'numeric', timeZone: 'Europe/Rome'
  }).formatToParts(now);
  const fields = Object.fromEntries(parts.map(({type, value}) => [type, Number(value)]));
  return new Date(fields.year, fields.month - 1, fields.day, 12);
}
