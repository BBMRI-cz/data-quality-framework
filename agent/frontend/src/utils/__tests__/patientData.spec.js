import { describe, expect, it } from 'vitest';
import {
  codingSystemLabel,
  detectRecordKind,
  flatEntries,
  groupBundle,
  humanizeKey,
  patientSummary,
  prettyJson,
  resourceSummary,
} from '@/utils/patientData.js';
import { FHIR_BUNDLE, OMOP_PERSON } from '@/components/patient/__tests__/fixtures.js';

describe('detectRecordKind', () => {
  it('classifies payloads by shape', () => {
    expect(detectRecordKind(OMOP_PERSON)).toBe('flat');
    expect(detectRecordKind(FHIR_BUNDLE)).toBe('fhir-bundle');
    expect(detectRecordKind({ resourceType: 'Patient', id: 'x' })).toBe('fhir-resource');
    expect(detectRecordKind({ a: 1, b: { c: 2 } })).toBe('json');
    expect(detectRecordKind({ status: 'ok', count: 1 })).toBe('json');
    expect(detectRecordKind({ person_id: 1, nested: {} })).toBe('json');
    expect(detectRecordKind([1, 2, 3])).toBe('json');
    expect(detectRecordKind(null)).toBe('json');
  });
});

describe('humanizeKey', () => {
  it('converts field names to sentence case', () => {
    expect(humanizeKey('year_of_birth')).toBe('Year of birth');
    expect(humanizeKey('birthDate')).toBe('Birth date');
    expect(humanizeKey('person_id')).toBe('Person ID');
  });
});

describe('flatEntries', () => {
  it('orders OMOP person keys and marks empty values', () => {
    const entries = flatEntries(OMOP_PERSON);
    expect(entries.slice(0, 3).map((entry) => entry.key)).toEqual([
      'person_id',
      'person_source_value',
      'gender_concept_id',
    ]);
    const provider = entries.find((entry) => entry.key === 'provider_id');
    expect(provider.empty).toBe(true);
    expect(provider.label).toBe('Provider ID');
    const year = entries.find((entry) => entry.key === 'year_of_birth');
    expect(year.empty).toBe(false);
    expect(year.value).toBe(2025);
  });
});

describe('codingSystemLabel', () => {
  it('shortens known and unknown systems', () => {
    expect(codingSystemLabel('http://hl7.org/fhir/sid/icd-10')).toBe('ICD-10');
    expect(codingSystemLabel('http://loinc.org')).toBe('LOINC');
    expect(codingSystemLabel('urn:oid:2.16.840.1.113883.6.43.1')).toBe('ICD-O-3');
    expect(codingSystemLabel('https://example.org/fhir/sid/custom-terms')).toBe('custom-terms');
    expect(codingSystemLabel(undefined)).toBeNull();
  });
});

describe('groupBundle', () => {
  it('splits out the Patient and groups the rest by type', () => {
    const { patient, groups, total } = groupBundle(FHIR_BUNDLE);
    expect(patient.id).toBe('bbmri-26');
    expect(total).toBe(5);
    expect(groups.map((group) => `${group.type}(${group.resources.length})`)).toEqual([
      'Condition(2)',
      'Observation(1)',
      'Specimen(1)',
    ]);
  });

  it('treats a single resource as a one-entry bundle', () => {
    const { patient, groups } = groupBundle({ resourceType: 'Condition', id: 'c1' });
    expect(patient).toBeNull();
    expect(groups).toHaveLength(1);
    expect(groups[0].resources[0].id).toBe('c1');
  });
});

describe('patientSummary', () => {
  it('lists the readable patient rows', () => {
    const rows = patientSummary(FHIR_BUNDLE.entry[0].resource);
    expect(rows).toContainEqual({ label: 'ID', value: 'bbmri-26' });
    expect(rows).toContainEqual({ label: 'Identifier', value: '89' });
    expect(rows).toContainEqual({ label: 'Gender', value: 'female' });
    expect(rows).toContainEqual({ label: 'Birth date', value: '1889-11-18' });
    expect(rows.some((row) => row.label === 'Deceased')).toBe(false);
  });

  it('reports deceased from date or boolean', () => {
    expect(patientSummary({ deceasedDateTime: '2020' })).toContainEqual({
      label: 'Deceased',
      value: 'Yes',
    });
    expect(patientSummary({ deceasedBoolean: false })).toContainEqual({
      label: 'Deceased',
      value: 'No',
    });
  });
});

describe('resourceSummary', () => {
  it('summarizes a Condition', () => {
    const condition = FHIR_BUNDLE.entry[1].resource;
    const summary = resourceSummary(condition);
    expect(summary.code).toBe('W59.9');
    expect(summary.system).toBe('ICD-10');
    expect(summary.date).toBeNull();
    expect(summary.status).toBe('active');
    expect(resourceSummary(FHIR_BUNDLE.entry[2].resource).date).toBe('2003-11-10');
  });

  it('summarizes an Observation', () => {
    const summary = resourceSummary(FHIR_BUNDLE.entry[3].resource);
    expect(summary.code).toBe('39156-5');
    expect(summary.system).toBe('LOINC');
    expect(summary.value).toBe('24.5 kg/m2');
    expect(summary.status).toBe('final');
    expect(summary.date).toBe('2003-11-10');
  });

  it('summarizes a Specimen from collection.collectedDateTime', () => {
    const summary = resourceSummary(FHIR_BUNDLE.entry[4].resource);
    expect(summary.date).toBe('2003-11-10');
    expect(summary.code).toBe('445395005');
    expect(summary.system).toBe('SNOMED CT');
  });
});

describe('prettyJson', () => {
  it('indents with two spaces', () => {
    expect(prettyJson({ a: 1 })).toBe('{\n  "a": 1\n}');
  });
});
