/**
 * Pure matching rules. A match needs BOTH people's filters to accept the other.
 * A person whose country or language is unknown can never satisfy an include-type filter
 * (local only, favourite countries, languages) but is not removed by an exclude filter.
 * Exclusion wins when a country is in both lists.
 */
export interface Filters { gender: 'any' | 'male' | 'female'; localOnly: boolean; countriesInclude: string[]; countriesExclude: string[]; languages: string[] }
export interface Person { country: string | null; language: string | null; gender: string | null }

const codes = (v: unknown, re: RegExp, lower: boolean) =>
  Array.isArray(v) ? [...new Set(v.map((x) => String(x)).filter((x) => re.test(x)).map((x) => (lower ? x.toLowerCase() : x.toUpperCase())))].slice(0, 30) : [];

export function normalizeFilters(f: any): Filters {
  f = f && typeof f === 'object' ? f : {};
  return {
    gender: ['any', 'male', 'female'].includes(f.gender ?? f.genderFilter) ? (f.gender ?? f.genderFilter) : 'any',
    localOnly: f.localOnly === true,
    countriesInclude: codes(f.countriesInclude, /^[A-Za-z]{2}$/, false),
    countriesExclude: codes(f.countriesExclude, /^[A-Za-z]{2}$/, false),
    languages: codes(f.languages, /^[A-Za-z]{2,3}$/, true),
  };
}

export function accepts(f: Filters, viewer: Person, p: Person): boolean {
  if (f.gender !== 'any' && p.gender !== f.gender) return false;
  const c = p.country?.toUpperCase() ?? null;
  const l = p.language?.toLowerCase() ?? null;
  if (c && f.countriesExclude.includes(c)) return false;
  if (f.localOnly && (!c || !viewer.country || c !== viewer.country.toUpperCase())) return false;
  if (f.countriesInclude.length && (!c || !f.countriesInclude.includes(c))) return false;
  if (f.languages.length && (!l || !f.languages.includes(l))) return false;
  return true;
}

export const compatible = (a: { filters: Filters } & Person, b: { filters: Filters } & Person) =>
  accepts(a.filters, a, b) && accepts(b.filters, b, a);
