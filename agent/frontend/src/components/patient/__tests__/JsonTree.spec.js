import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import JsonTree from '@/components/patient/JsonTree.vue';

describe('JsonTree', () => {
  it('summarises containers with singular and plural counts', () => {
    const wrapper = mount(JsonTree, {
      props: { data: { one: { a: 1 }, many: [1, 2] }, expandDepth: 1 },
    });

    expect(wrapper.text()).toContain('{…} 2 keys');
    expect(wrapper.text()).toContain('{…} 1 key');
    expect(wrapper.text()).toContain('[…] 2 items');
  });

  it('renders scalar values as text with a type class', async () => {
    const wrapper = mount(JsonTree, {
      props: { data: { name: '<b>x</b>', count: 3, flag: true, empty: null } },
    });

    expect(wrapper.find('.json-string').text()).toBe('"<b>x</b>"');
    expect(wrapper.find('b').exists()).toBe(false);
    expect(wrapper.find('.json-number').text()).toBe('3');
    expect(wrapper.find('.json-boolean').text()).toBe('true');
    expect(wrapper.find('.json-null').text()).toBe('null');
  });

  it('renders collapsed children only after expanding', async () => {
    const wrapper = mount(JsonTree, {
      props: { data: { nested: { deep: 'value' } }, expandDepth: 1 },
    });

    expect(wrapper.text()).not.toContain('deep');
    await wrapper.findAll('.json-tree-toggle')[1].trigger('click');
    expect(wrapper.text()).toContain('deep');
  });
});
