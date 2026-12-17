import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import FormSwitch from '@/components/forms/FormSwitch.vue';

function mountSwitch(props = {}) {
  return mount(FormSwitch, {
    props: { id: 'demo-switch', label: 'Demo switch', modelValue: false, ...props },
  });
}

describe('FormSwitch', () => {
  it('renders a switch input wired to the label', () => {
    const wrapper = mountSwitch({ icon: 'bi-cloud-upload' });

    const input = wrapper.find('#demo-switch');
    expect(input.attributes('type')).toBe('checkbox');
    expect(input.attributes('role')).toBe('switch');

    const label = wrapper.find('label');
    expect(label.attributes('for')).toBe('demo-switch');
    expect(label.text()).toContain('Demo switch');
    expect(label.find('i').classes()).toContain('bi-cloud-upload');
  });

  it('shows help text when provided', () => {
    const wrapper = mountSwitch({ helpText: 'Some guidance' });
    expect(wrapper.find('small.form-help').text()).toBe('Some guidance');
    expect(mountSwitch().find('small.form-help').exists()).toBe(false);
  });

  it('emits update:modelValue with the new checked state on change', async () => {
    const wrapper = mountSwitch();

    await wrapper.find('input').setValue(true);
    expect(wrapper.emitted('update:modelValue')).toEqual([[true]]);

    await wrapper.find('input').setValue(false);
    expect(wrapper.emitted('update:modelValue')).toEqual([[true], [false]]);
  });

  it('reflects modelValue in the checked attribute', () => {
    expect(mountSwitch({ modelValue: true }).find('input').element.checked).toBe(true);
    expect(mountSwitch({ modelValue: false }).find('input').element.checked).toBe(false);
  });

  it('respects disabled', () => {
    const wrapper = mountSwitch({ disabled: true });
    expect(wrapper.find('input').attributes('disabled')).toBeDefined();
  });
});
