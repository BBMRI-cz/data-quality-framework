/**
 * Pure helpers for presenting fetched patient records (OMOP rows, FHIR bundles, arbitrary JSON).
 */

const OMOP_PERSON_ORDER = [
  'person_id',
  'person_source_value',
  'gender_concept_id',
  'gender_source_value',
  'gender_source_concept_id',
  'year_of_birth',
  'month_of_birth',
  'day_of_birth',
  'birth_datetime',
  'race_concept_id',
  'race_source_value',
  'race_source_concept_id',
  'ethnicity_concept_id',
  'ethnicity_source_value',
  'ethnicity_source_concept_id',
  'location_id',
  'provider_id',
  'care_site_id',
];

const KNOWN_SYSTEMS = {
  'http://hl7.org/fhir/sid/icd-10': 'ICD-10',
  'http://hl7.org/fhir/sid/icd-10-cm': 'ICD-10-CM',
  'http://loinc.org': 'LOINC',
  'http://snomed.info/sct': 'SNOMED CT',
  'urn:oid:2.16.840.1.113883.6.43.1': 'ICD-O-3',
  'http://unitsofmeasure.org': 'UCUM',
};

const DATE_PATHS = [
  ['effectiveDateTime'],
  ['effectivePeriod', 'start'],
  ['onsetDateTime'],
  ['recordedDate'],
  ['collection', 'collectedDateTime'],
  ['performedDateTime'],
  ['issued'],
  ['authoredOn'],
  ['date'],
];

/**
 * Classify a fetched patient payload for view selection.
 *
 * @param {*} data - Response of the entity endpoint
 * @returns {'fhir-bundle'|'fhir-resource'|'flat'|'json'} Record kind
 */
export function detectRecordKind(data) {
  if (data === null || typeof data !== 'object' || Array.isArray(data)) {
    return 'json';
  }
  if (data.resourceType === 'Bundle') {
    return 'fhir-bundle';
  }
  if (typeof data.resourceType === 'string') {
    return 'fhir-resource';
  }
  const isFlat =
    'person_id' in data &&
    Object.values(data).every(
      (value) => value === null || ['string', 'number', 'boolean'].includes(typeof value)
    );
  return isFlat ? 'flat' : 'json';
}

/**
 * Convert a snake_case or camelCase field name to a human-readable label.
 *
 * @param {string} key - Raw field name
 * @returns {string} Sentence-case label, e.g. 'Year of birth'
 */
export function humanizeKey(key) {
  const words = String(key)
    .replace(/([a-z0-9])([A-Z])/g, '$1 $2')
    .split(/[_\s]+/)
    .filter(Boolean)
    .map((word) => (word.toLowerCase() === 'id' ? 'ID' : word.toLowerCase()));
  if (words.length === 0) {
    return String(key);
  }
  words[0] = words[0].charAt(0).toUpperCase() + words[0].slice(1);
  return words.join(' ');
}

/**
 * Build ordered label/value entries for a flat record such as an OMOP person row.
 *
 * @param {Object} data - Flat object with scalar values
 * @returns {Array<{key: string, label: string, value: *, empty: boolean}>} Entries
 */
export function flatEntries(data) {
  const keys = Object.keys(data);
  const ordered = [
    ...OMOP_PERSON_ORDER.filter((key) => keys.includes(key)),
    ...keys.filter((key) => !OMOP_PERSON_ORDER.includes(key)).sort(),
  ];
  return ordered.map((key) => {
    const value = data[key];
    return {
      key,
      label: humanizeKey(key),
      value,
      empty: value === null || value === undefined || value === '',
    };
  });
}

/**
 * Map a FHIR coding system URL to a short readable label.
 *
 * @param {string} system - Coding system URI
 * @returns {string|null} Label for known systems, else the last path segment
 */
export function codingSystemLabel(system) {
  if (!system) {
    return null;
  }
  if (KNOWN_SYSTEMS[system]) {
    return KNOWN_SYSTEMS[system];
  }
  const segment = String(system).replace(/\/+$/, '').split('/').pop();
  return segment || String(system);
}

/**
 * Split a FHIR Bundle (or single resource) into the Patient resource and groups by type.
 *
 * @param {Object} bundle - Bundle resource or a single resource
 * @returns {{patient: Object|null, groups: Array<{type: string, resources: Array<Object>}>, total: number}} Grouped view
 */
export function groupBundle(bundle) {
  let entries;
  if (bundle?.resourceType === 'Bundle') {
    entries = Array.isArray(bundle.entry) ? bundle.entry : [];
  } else if (bundle && typeof bundle === 'object' && typeof bundle.resourceType === 'string') {
    entries = [{ resource: bundle }];
  } else {
    entries = [];
  }
  const resources = entries.map((entry) => entry?.resource).filter((resource) => resource);

  let patient = null;
  const rest = [];
  for (const resource of resources) {
    if (!patient && resource.resourceType === 'Patient') {
      patient = resource;
    } else {
      rest.push(resource);
    }
  }

  const byType = new Map();
  for (const resource of rest) {
    const type = resource.resourceType || 'Unknown';
    if (!byType.has(type)) {
      byType.set(type, []);
    }
    byType.get(type).push(resource);
  }
  const groups = [...byType.entries()]
    .sort(([a], [b]) => a.localeCompare(b))
    .map(([type, typeResources]) => ({ type, resources: typeResources }));

  const total =
    bundle?.resourceType === 'Bundle' && typeof bundle.total === 'number'
      ? bundle.total
      : resources.length;
  return { patient, groups, total };
}

/**
 * Build readable label/value rows for a FHIR Patient resource.
 *
 * @param {Object} patient - Patient resource
 * @returns {Array<{label: string, value: string}>} Rows without a value are omitted
 */
export function patientSummary(patient) {
  if (!patient) {
    return [];
  }
  const rows = [];
  if (patient.id) {
    rows.push({ label: 'ID', value: String(patient.id) });
  }
  const identifiers = (patient.identifier || [])
    .map((identifier) => identifier?.value)
    .filter(Boolean)
    .join(', ');
  if (identifiers) {
    rows.push({ label: 'Identifier', value: identifiers });
  }
  if (patient.gender) {
    rows.push({ label: 'Gender', value: patient.gender });
  }
  if (patient.birthDate) {
    rows.push({ label: 'Birth date', value: patient.birthDate });
  }
  if (patient.deceasedDateTime) {
    rows.push({ label: 'Deceased', value: 'Yes' });
  } else if (typeof patient.deceasedBoolean === 'boolean') {
    rows.push({ label: 'Deceased', value: patient.deceasedBoolean ? 'Yes' : 'No' });
  }
  return rows;
}

function firstCoding(resource) {
  const concepts = [
    resource.code,
    resource.type,
    Array.isArray(resource.category) ? resource.category[0] : null,
  ];
  for (const concept of concepts) {
    if (concept?.coding?.[0]) {
      return concept.coding[0];
    }
  }
  return null;
}

function conceptText(resource) {
  const concepts = [
    resource.code,
    resource.type,
    Array.isArray(resource.category) ? resource.category[0] : null,
  ];
  for (const concept of concepts) {
    if (concept?.text) {
      return concept.text;
    }
  }
  return null;
}

function firstValue(resource, paths) {
  for (const path of paths) {
    let current = resource;
    for (const segment of path) {
      current = current?.[segment];
    }
    if (current !== undefined && current !== null) {
      return current;
    }
  }
  return null;
}

function resourceValue(resource) {
  const quantity = resource.valueQuantity;
  if (quantity && quantity.value !== undefined && quantity.value !== null) {
    return quantity.unit ? `${quantity.value} ${quantity.unit}` : String(quantity.value);
  }
  const concept = resource.valueCodeableConcept;
  if (concept) {
    const coding = concept.coding?.[0];
    const text = coding?.display || coding?.code || concept.text;
    if (text) {
      return String(text);
    }
  }
  for (const key of ['valueString', 'valueBoolean', 'valueInteger', 'valueDateTime']) {
    if (resource[key] !== undefined && resource[key] !== null) {
      return String(resource[key]);
    }
  }
  return null;
}

/**
 * Extract the key fields of a FHIR resource for the compact list row.
 *
 * @param {Object} resource - Any FHIR resource
 * @returns {{id: string|null, code: string|null, system: string|null, date: string|null, status: string|null, value: string|null}} Summary fields
 */
export function resourceSummary(resource) {
  const coding = firstCoding(resource);
  let code = null;
  let system = null;
  if (coding) {
    code = coding.display || coding.code || null;
    system = codingSystemLabel(coding.system);
  } else {
    code = conceptText(resource);
  }

  let status = null;
  if (resource.status !== undefined && resource.status !== null) {
    status = String(resource.status);
  } else if (resource.clinicalStatus?.coding?.[0]?.code) {
    status = resource.clinicalStatus.coding[0].code;
  }

  const date = firstValue(resource, DATE_PATHS);

  return {
    id: resource.id ?? null,
    code: code ? String(code) : null,
    system,
    date: date !== null ? String(date) : null,
    status,
    value: resourceValue(resource),
  };
}

/**
 * Pretty-print a value as JSON for the raw view and clipboard copy.
 *
 * @param {*} data - Any value
 * @returns {string} Indented JSON string
 */
export function prettyJson(data) {
  return JSON.stringify(data, null, 2);
}
