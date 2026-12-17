<template>
  <div class="page-wrap">
    <el-tabs v-model="activeTab" class="dict-tabs">
      <!-- 字典类型 -->
      <el-tab-pane label="字典类型" name="type">
        <el-form :inline="true" :model="typeQuery" @submit.prevent>
          <el-form-item label="字典名称">
            <el-input v-model="typeQuery.dictName" placeholder="字典名称" clearable style="width: 150px" />
          </el-form-item>
          <el-form-item label="类型编码">
            <el-input v-model="typeQuery.dictType" placeholder="如 sys_user_sex" clearable style="width: 160px" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="loadTypes">查询</el-button>
            <el-button @click="resetTypeQuery">重置</el-button>
          </el-form-item>
        </el-form>

        <div class="toolbar">
          <el-button type="primary" v-permission="'system:dict:add'" @click="openTypeAdd">新增字典类型</el-button>
        </div>

        <el-table :data="typeRows" border v-loading="typeLoading">
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column prop="dictName" label="字典名称" min-width="140" />
          <el-table-column prop="dictType" label="类型编码" min-width="160" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="row.status === 0 ? 'success' : 'info'" size="small">
                {{ row.status === 0 ? '正常' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
          <el-table-column label="操作" width="240" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="viewData(row)">字典数据</el-button>
              <el-button link type="primary" v-permission="'system:dict:edit'" @click="openTypeEdit(row)">修改</el-button>
              <el-button link type="danger" v-permission="'system:dict:remove'" @click="onDeleteType(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>

        <el-pagination
          class="pager"
          background
          layout="total, sizes, prev, pager, next"
          :total="typeTotal"
          :current-page="typeQuery.pageNum"
          :page-size="typeQuery.pageSize"
          :page-sizes="[10, 20, 50]"
          @current-change="(p) => { typeQuery.pageNum = p; loadTypes() }"
          @size-change="(s) => { typeQuery.pageSize = s; typeQuery.pageNum = 1; loadTypes() }"
        />
      </el-tab-pane>

      <!-- 字典数据 -->
      <el-tab-pane label="字典数据" name="data">
        <el-form :inline="true" :model="dataQuery" @submit.prevent>
          <el-form-item label="字典类型">
            <el-select v-model="dataQuery.dictType" placeholder="全部类型" clearable filterable style="width: 200px">
              <el-option v-for="t in typeOptions" :key="t.dictType" :label="`${t.dictName} (${t.dictType})`" :value="t.dictType" />
            </el-select>
          </el-form-item>
          <el-form-item label="标签">
            <el-input v-model="dataQuery.dictLabel" placeholder="显示标签" clearable style="width: 150px" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="loadData">查询</el-button>
            <el-button @click="resetDataQuery">重置</el-button>
          </el-form-item>
        </el-form>

        <div class="toolbar">
          <el-button type="primary" v-permission="'system:dict:add'" @click="openDataAdd">新增字典数据</el-button>
          <el-button type="danger" :disabled="!dataSelection.length" v-permission="'system:dict:remove'" @click="onBatchDeleteData">
            批量删除
          </el-button>
        </div>

        <el-table :data="dataRows" border v-loading="dataLoading" @selection-change="(s) => (dataSelection = s)">
          <el-table-column type="selection" width="50" />
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column prop="dictType" label="字典类型" min-width="150" />
          <el-table-column prop="dictLabel" label="显示标签" min-width="120" />
          <el-table-column prop="dictValue" label="存储值" min-width="110" />
          <el-table-column prop="sort" label="排序" width="80" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="row.status === 0 ? 'success' : 'info'" size="small">
                {{ row.status === 0 ? '正常' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip />
          <el-table-column label="操作" width="140" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" v-permission="'system:dict:edit'" @click="openDataEdit(row)">修改</el-button>
              <el-button link type="danger" v-permission="'system:dict:remove'" @click="onDeleteData(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>

        <el-pagination
          class="pager"
          background
          layout="total, sizes, prev, pager, next"
          :total="dataTotal"
          :current-page="dataQuery.pageNum"
          :page-size="dataQuery.pageSize"
          :page-sizes="[10, 20, 50]"
          @current-change="(p) => { dataQuery.pageNum = p; loadData() }"
          @size-change="(s) => { dataQuery.pageSize = s; dataQuery.pageNum = 1; loadData() }"
        />
      </el-tab-pane>
    </el-tabs>

    <!-- 字典类型弹窗 -->
    <el-dialog v-model="typeDialog.visible" :title="typeDialog.isEdit ? '修改字典类型' : '新增字典类型'" width="480px">
      <el-form ref="typeFormRef" :model="typeForm" :rules="typeRules" label-width="100px">
        <el-form-item label="字典名称" prop="dictName">
          <el-input v-model="typeForm.dictName" placeholder="如 用户性别" />
        </el-form-item>
        <el-form-item label="类型编码" prop="dictType">
          <el-input v-model="typeForm.dictType" placeholder="小写字母/数字/下划线，如 sys_user_sex" :disabled="typeDialog.isEdit && typeDialog.used" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="typeForm.status">
            <el-radio :label="0">正常</el-radio>
            <el-radio :label="1">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="typeForm.remark" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="typeDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitType">确定</el-button>
      </template>
    </el-dialog>

    <!-- 字典数据弹窗 -->
    <el-dialog v-model="dataDialog.visible" :title="dataDialog.isEdit ? '修改字典数据' : '新增字典数据'" width="480px">
      <el-form ref="dataFormRef" :model="dataForm" :rules="dataRules" label-width="100px">
        <el-form-item label="字典类型" prop="dictType">
          <el-select v-model="dataForm.dictType" placeholder="选择字典类型" filterable style="width: 100%">
            <el-option v-for="t in typeOptions" :key="t.dictType" :label="`${t.dictName} (${t.dictType})`" :value="t.dictType" />
          </el-select>
        </el-form-item>
        <el-form-item label="显示标签" prop="dictLabel">
          <el-input v-model="dataForm.dictLabel" placeholder="如 男" />
        </el-form-item>
        <el-form-item label="存储值" prop="dictValue">
          <el-input v-model="dataForm.dictValue" placeholder="如 1" />
        </el-form-item>
        <el-form-item label="排序" prop="sort">
          <el-input-number v-model="dataForm.sort" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="dataForm.status">
            <el-radio :label="0">正常</el-radio>
            <el-radio :label="1">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="dataForm.remark" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dataDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitData">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  listDictTypes,
  dictTypeOptions,
  getDictType,
  addDictType,
  updateDictType,
  deleteDictType,
  listDictData,
  getDictData,
  addDictData,
  updateDictData,
  deleteDictData
} from '@/api/dict'

const activeTab = ref('type')
const submitting = ref(false)
const typeOptions = ref([])

// ---- 字典类型 ----
const typeLoading = ref(false)
const typeRows = ref([])
const typeTotal = ref(0)
const typeQuery = reactive({ pageNum: 1, pageSize: 10, dictName: '', dictType: '' })
const typeDialog = reactive({ visible: false, isEdit: false, id: null, used: false })
const typeFormRef = ref()
const typeForm = reactive({ dictName: '', dictType: '', status: 0, remark: '' })
const typeRules = {
  dictName: [{ required: true, message: '请输入字典名称', trigger: 'blur' }],
  dictType: [
    { required: true, message: '请输入字典类型编码', trigger: 'blur' },
    { pattern: /^[a-z][a-z0-9_]*$/, message: '只能包含小写字母、数字、下划线，且以字母开头', trigger: 'blur' }
  ]
}

// ---- 字典数据 ----
const dataLoading = ref(false)
const dataRows = ref([])
const dataTotal = ref(0)
const dataSelection = ref([])
const dataQuery = reactive({ pageNum: 1, pageSize: 10, dictType: '', dictLabel: '' })
const dataDialog = reactive({ visible: false, isEdit: false, id: null })
const dataFormRef = ref()
const dataForm = reactive({ dictType: '', dictLabel: '', dictValue: '', sort: 0, status: 0, remark: '' })
const dataRules = {
  dictType: [{ required: true, message: '请选择字典类型', trigger: 'change' }],
  dictLabel: [{ required: true, message: '请输入显示标签', trigger: 'blur' }],
  dictValue: [{ required: true, message: '请输入存储值', trigger: 'blur' }]
}

async function loadTypes() {
  typeLoading.value = true
  try {
    const data = await listDictTypes(typeQuery)
    typeRows.value = data.rows || []
    typeTotal.value = data.total || 0
  } finally {
    typeLoading.value = false
  }
}
function resetTypeQuery() {
  Object.assign(typeQuery, { pageNum: 1, dictName: '', dictType: '' })
  loadTypes()
}
async function loadTypeOptions() {
  typeOptions.value = (await dictTypeOptions()) || []
}
async function loadData() {
  dataLoading.value = true
  try {
    const params = { ...dataQuery }
    Object.keys(params).forEach((k) => {
      if (params[k] === '' || params[k] === undefined || params[k] === null) delete params[k]
    })
    const data = await listDictData(params)
    dataRows.value = data.rows || []
    dataTotal.value = data.total || 0
  } finally {
    dataLoading.value = false
  }
}
function resetDataQuery() {
  Object.assign(dataQuery, { pageNum: 1, dictType: '', dictLabel: '' })
  loadData()
}
function viewData(row) {
  dataQuery.dictType = row.dictType
  dataQuery.pageNum = 1
  activeTab.value = 'data'
  loadData()
}

function openTypeAdd() {
  Object.assign(typeForm, { dictName: '', dictType: '', status: 0, remark: '' })
  typeDialog.isEdit = false
  typeDialog.id = null
  typeDialog.used = false
  typeDialog.visible = true
}
async function openTypeEdit(row) {
  const data = await getDictType(row.id)
  Object.assign(typeForm, { dictName: data.dictName, dictType: data.dictType, status: data.status, remark: data.remark })
  typeDialog.isEdit = true
  typeDialog.id = row.id
  typeDialog.used = false
  typeDialog.visible = true
}
async function submitType() {
  try {
    await typeFormRef.value.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    if (typeDialog.isEdit) {
      await updateDictType(typeDialog.id, { ...typeForm })
      ElMessage.success('修改成功')
    } else {
      await addDictType({ ...typeForm })
      ElMessage.success('新增成功')
    }
    typeDialog.visible = false
    loadTypes()
    loadTypeOptions()
  } finally {
    submitting.value = false
  }
}
async function onDeleteType(row) {
  try {
    await ElMessageBox.confirm(`确定删除字典类型「${row.dictName}」吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteDictType(row.id)
  ElMessage.success('删除成功')
  loadTypes()
  loadTypeOptions()
}

function openDataAdd() {
  Object.assign(dataForm, { dictType: dataQuery.dictType || '', dictLabel: '', dictValue: '', sort: 0, status: 0, remark: '' })
  dataDialog.isEdit = false
  dataDialog.id = null
  dataDialog.visible = true
}
async function openDataEdit(row) {
  const data = await getDictData(row.id)
  Object.assign(dataForm, {
    dictType: data.dictType,
    dictLabel: data.dictLabel,
    dictValue: data.dictValue,
    sort: data.sort,
    status: data.status,
    remark: data.remark
  })
  dataDialog.isEdit = true
  dataDialog.id = row.id
  dataDialog.visible = true
}
async function submitData() {
  try {
    await dataFormRef.value.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    if (dataDialog.isEdit) {
      await updateDictData(dataDialog.id, { ...dataForm })
      ElMessage.success('修改成功')
    } else {
      await addDictData({ ...dataForm })
      ElMessage.success('新增成功')
    }
    dataDialog.visible = false
    loadData()
  } finally {
    submitting.value = false
  }
}
async function onDeleteData(row) {
  try {
    await ElMessageBox.confirm(`确定删除字典数据「${row.dictLabel}」吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteDictData(row.id)
  ElMessage.success('删除成功')
  loadData()
}
async function onBatchDeleteData() {
  const ids = dataSelection.value.map((r) => r.id).join(',')
  try {
    await ElMessageBox.confirm(`确定删除选中的 ${dataSelection.value.length} 条字典数据吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteDictData(ids)
  ElMessage.success('删除成功')
  loadData()
}

onMounted(() => {
  loadTypes()
  loadTypeOptions()
  loadData()
})
</script>

<style scoped>
.dict-tabs {
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-light);
  border-radius: 4px;
  padding: 8px 16px 16px;
}
.toolbar {
  margin-bottom: 12px;
  display: flex;
  align-items: center;
  gap: 8px;
}
.pager {
  margin-top: 14px;
  justify-content: flex-end;
}
</style>
