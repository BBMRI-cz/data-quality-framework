export const OMOP_PERSON = {
  person_id: 89,
  gender_concept_id: 8532,
  year_of_birth: 2025,
  month_of_birth: 6,
  day_of_birth: 12,
  birth_datetime: '2025-06-12 00:00:00.0',
  race_concept_id: 8527,
  race_source_value: 'white',
  ethnicity_concept_id: 38003563,
  ethnicity_source_value: 'hispanic',
  gender_source_value: 'F',
  person_source_value: '1283157b-62e9-4290-b0e0-8b9a9742ce80',
  location_id: 51,
  gender_source_concept_id: 0,
  race_source_concept_id: 0,
  ethnicity_source_concept_id: 0,
  provider_id: null,
};

export const FHIR_BUNDLE = {
  resourceType: 'Bundle',
  type: 'searchset',
  total: 5,
  entry: [
    {
      fullUrl: 'https://fhir.example.org/Patient/bbmri-26',
      resource: {
        resourceType: 'Patient',
        id: 'bbmri-26',
        identifier: [
          {
            system: 'https://omop.bbmri-eric.eu/fhir/sid/person-id',
            value: '89',
          },
        ],
        gender: 'female',
        birthDate: '1889-11-18',
      },
    },
    {
      fullUrl: 'https://fhir.example.org/Condition/cond-1',
      resource: {
        resourceType: 'Condition',
        id: 'cond-1',
        clinicalStatus: {
          coding: [
            { system: 'http://terminology.hl7.org/CodeSystem/condition-clinical', code: 'active' },
          ],
        },
        code: {
          coding: [{ system: 'http://hl7.org/fhir/sid/icd-10', code: 'W59.9' }],
        },
      },
    },
    {
      fullUrl: 'https://fhir.example.org/Condition/cond-2',
      resource: {
        resourceType: 'Condition',
        id: 'cond-2',
        code: {
          coding: [{ system: 'http://hl7.org/fhir/sid/icd-10', code: 'P64.2' }],
        },
        onsetDateTime: '2003-11-10',
      },
    },
    {
      fullUrl: 'https://fhir.example.org/Observation/obs-1',
      resource: {
        resourceType: 'Observation',
        id: 'obs-1',
        status: 'final',
        category: [
          {
            coding: [
              {
                system: 'http://terminology.hl7.org/CodeSystem/observation-category',
                code: 'vital-signs',
              },
            ],
          },
        ],
        code: {
          coding: [{ system: 'http://loinc.org', code: '39156-5' }],
        },
        effectiveDateTime: '2003-11-10',
        valueQuantity: {
          value: 24.5,
          unit: 'kg/m2',
          system: 'http://unitsofmeasure.org',
          code: 'kg/m2',
        },
      },
    },
    {
      fullUrl: 'https://fhir.example.org/Specimen/spec-1',
      resource: {
        resourceType: 'Specimen',
        id: 'spec-1',
        type: {
          coding: [{ system: 'http://snomed.info/sct', code: '445395005' }],
        },
        collection: {
          collectedDateTime: '2003-11-10',
          bodySite: {
            coding: [{ system: 'urn:oid:2.16.840.1.113883.6.43.1', code: 'C61.3' }],
          },
        },
      },
    },
  ],
};
