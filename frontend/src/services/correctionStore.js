function isPickupDate(value) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const date = new Date(value + 'T00:00:00Z');
  return !Number.isNaN(date.getTime()) && date.toISOString().slice(0, 10) === value;
}

export function correctionStore({key, materials:allowed}) {
  return {readCorrections, updateCorrections, createPersonalCalendar};

  function isMaterialList(values) {
    return Array.isArray(values) && new Set(values).size === values.length &&
      values.every(value => allowed.has(value));
  }

  function readCorrections(storage) {
    try {
      const saved = JSON.parse(storage.getItem(key));
      if (saved && !Array.isArray(saved) && typeof saved === 'object') {
        return validCorrections(saved);
      }
    } catch { /* Missing or damaged storage does not prevent offline launch. */ }
    return {};
  }

  function validCorrections(saved) {
    return Object.fromEntries(Object.entries(saved)
      .filter(([date, materials]) => isPickupDate(date) && isMaterialList(materials)));
  }

  function updateCorrections(edits, date, materials) {
    if (!isPickupDate(date) || (materials !== null && !isMaterialList(materials))) {
      throw new Error('Invalid personal correction');
    }
    const next = { ...edits };
    if (materials === null) delete next[date];
    else next[date] = [...materials];
    return next;
  }

  function createPersonalCalendar(base, storage = null) {
    let edits = storage ? readCorrections(storage) : {};

    function change(date, materials) {
      const next = updateCorrections(storage ? readCorrections(storage) : edits, date, materials);
      // Keep the current view intact if persistence fails.
      if (storage) storage.setItem(key, JSON.stringify(next));
      edits = next;
    }

    return {
      has: date => Object.hasOwn(edits, date),
      materials: date => edits[date] ?? base[date] ?? [],
      effective: () => ({ ...base, ...edits }),
      entries: () => ({ ...edits }),
      replace: updated => { edits = validCorrections(updated); },
      save: (date, materials) => change(date, materials),
      reset: date => change(date, null),
    };
  }

}
