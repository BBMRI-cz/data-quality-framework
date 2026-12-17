<template>
  <div class="switch-field">
    <div class="switch-row">
      <input
        :id="id"
        type="checkbox"
        role="switch"
        class="switch-input"
        :checked="modelValue"
        :disabled="disabled"
        @change="emit('update:modelValue', $event.target.checked)"
      />
      <label :for="id" class="switch-label">
        <i v-if="icon" :class="['bi', icon]"></i>
        <span>{{ label }}</span>
      </label>
    </div>

    <small v-if="helpText" class="form-help">
      {{ helpText }}
    </small>
  </div>
</template>

<script setup>
  defineProps({
    id: {
      type: String,
      required: true,
    },
    modelValue: {
      type: Boolean,
      default: false,
    },
    label: {
      type: String,
      default: '',
    },
    icon: {
      type: String,
      default: '',
    },
    helpText: {
      type: String,
      default: '',
    },
    disabled: {
      type: Boolean,
      default: false,
    },
  });

  const emit = defineEmits(['update:modelValue']);
</script>

<style scoped>
  .switch-field {
    margin-bottom: var(--spacing-xl);
  }

  .switch-row {
    display: flex;
    align-items: center;
    gap: var(--spacing-sm);
  }

  .switch-input {
    appearance: none;
    -webkit-appearance: none;
    position: relative;
    flex-shrink: 0;
    width: 2.75rem;
    height: 1.5rem;
    margin: 0;
    border: none;
    border-radius: 999px;
    background-color: var(--color-gray-300);
    cursor: pointer;
    transition: all var(--transition-base);
  }

  .switch-input::before {
    content: '';
    position: absolute;
    top: 0.1875rem;
    left: 0.1875rem;
    width: 1.125rem;
    height: 1.125rem;
    border-radius: 50%;
    background: #fff;
    transition: all var(--transition-base);
  }

  .switch-input:checked {
    background-color: var(--color-primary);
  }

  .switch-input:checked::before {
    transform: translateX(1.25rem);
  }

  .switch-input:focus {
    outline: none;
    box-shadow: 0 0 0 4px rgba(102, 126, 234, 0.1);
  }

  .switch-input:disabled {
    opacity: 0.5;
    cursor: not-allowed;
  }

  .switch-label {
    display: flex;
    align-items: center;
    gap: var(--spacing-sm);
    margin: 0;
    font-size: 0.95rem;
    font-weight: 600;
    color: var(--color-gray-700);
    cursor: pointer;
  }

  .switch-label i {
    color: var(--color-primary);
    font-size: 1rem;
  }

  .switch-input:disabled ~ .switch-label {
    cursor: not-allowed;
  }

  .form-help {
    display: block;
    margin-top: var(--spacing-sm);
    font-size: 0.875rem;
    color: var(--color-gray-500);
    line-height: 1.4;
  }
</style>
