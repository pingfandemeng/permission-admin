<template>
  <el-form :model="model" label-width="110px">
    <el-form-item
      v-for="field in visibleFields"
      :key="field.fieldKey"
      :label="field.label"
      :required="isEdit(field) && field.required"
    >
      <el-input v-if="field.type === 'input'" v-model="model[field.fieldKey]" :disabled="!isEdit(field)" />
      <el-input v-else-if="field.type === 'textarea'" v-model="model[field.fieldKey]" type="textarea" :rows="3" :disabled="!isEdit(field)" />
      <el-input-number v-else-if="field.type === 'number'" v-model="model[field.fieldKey]" :disabled="!isEdit(field)" style="width: 100%" />
      <el-date-picker v-else-if="field.type === 'date'" v-model="model[field.fieldKey]" type="date" value-format="YYYY-MM-DD" :disabled="!isEdit(field)" style="width: 100%" />
      <el-date-picker v-else-if="field.type === 'datetime'" v-model="model[field.fieldKey]" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" :disabled="!isEdit(field)" style="width: 100%" />
      <el-switch v-else-if="field.type === 'switch'" v-model="model[field.fieldKey]" :disabled="!isEdit(field)" />
      <el-select v-else-if="['select', 'radio', 'role', 'user', 'dept', 'post'].includes(field.type)" v-model="model[field.fieldKey]" :disabled="!isEdit(field)" style="width: 100%">
        <el-option v-for="opt in optionsOf(field)" :key="String(opt.value)" :label="opt.label" :value="opt.value" />
      </el-select>
      <el-select v-else-if="field.type === 'checkbox'" v-model="model[field.fieldKey]" multiple :disabled="!isEdit(field)" style="width: 100%">
        <el-option v-for="opt in optionsOf(field)" :key="String(opt.value)" :label="opt.label" :value="opt.value" />
      </el-select>
      <div v-else-if="field.type === 'group'" class="group-title">{{ field.label }}</div>
      <el-input v-else v-model="model[field.fieldKey]" :disabled="!isEdit(field)" />
    </el-form-item>
  </el-form>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  schema: { type: [Object, String], default: () => ({ fields: [] }) },
  modelValue: { type: Object, default: () => ({}) },
  fieldAccess: { type: Object, default: () => ({}) },
  optionMap: { type: Object, default: () => ({}) }
})
const emit = defineEmits(['update:modelValue'])

const parsed = computed(() => {
  if (!props.schema) return { fields: [] }
  if (typeof props.schema === 'string') {
    try { return JSON.parse(props.schema) } catch { return { fields: [] } }
  }
  return props.schema
})
const model = computed({
  get: () => props.modelValue || {},
  set: (v) => emit('update:modelValue', v)
})
const visibleFields = computed(() => (parsed.value.fields || []).filter((f) => accessOf(f) !== 'hidden'))

function accessOf(field) {
  if (props.fieldAccess && props.fieldAccess[field.fieldKey]) return props.fieldAccess[field.fieldKey]
  return 'edit'
}
function isEdit(field) {
  return accessOf(field) === 'edit'
}
function optionsOf(field) {
  if (field.options && field.options.length) return field.options
  return props.optionMap[field.type] || []
}
</script>

<style scoped>
.group-title { font-weight: 600; color: #606266; }
</style>
