package com.example.permission.modules.system.dict.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.system.dict.dto.DictDataDTO;
import com.example.permission.modules.system.dict.dto.DictDataQuery;
import com.example.permission.modules.system.dict.dto.DictTypeDTO;
import com.example.permission.modules.system.dict.dto.DictTypeQuery;
import com.example.permission.modules.system.dict.entity.SysDictData;
import com.example.permission.modules.system.dict.entity.SysDictType;
import com.example.permission.modules.system.dict.mapper.DictDataMapper;
import com.example.permission.modules.system.dict.mapper.DictTypeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.List;

/**
 * 字典管理业务：字典类型 + 字典数据
 */
@Service
@RequiredArgsConstructor
public class DictService {

    private final DictTypeMapper dictTypeMapper;
    private final DictDataMapper dictDataMapper;

    // ---------------- 字典类型 ----------------

    public PageResult<SysDictType> typePage(DictTypeQuery query) {
        LambdaQueryWrapper<SysDictType> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getDictName())) {
            wrapper.like(SysDictType::getDictName, query.getDictName().trim());
        }
        if (StringUtils.hasText(query.getDictType())) {
            wrapper.like(SysDictType::getDictType, query.getDictType().trim());
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysDictType::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(SysDictType::getId);
        Page<SysDictType> page = dictTypeMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        return PageResult.of(page);
    }

    /** 全部启用字典类型（下拉框用，登录即可访问） */
    public List<SysDictType> typeOptions() {
        return dictTypeMapper.selectList(new LambdaQueryWrapper<SysDictType>()
                .eq(SysDictType::getStatus, Constants.STATUS_NORMAL)
                .orderByAsc(SysDictType::getId));
    }

    public SysDictType typeDetail(Long id) {
        SysDictType type = dictTypeMapper.selectById(id);
        if (type == null) {
            throw new ServiceException("字典类型不存在或已删除");
        }
        return type;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long typeAdd(DictTypeDTO dto) {
        String dictType = dto.getDictType().trim();
        Long count = dictTypeMapper.selectCount(new LambdaQueryWrapper<SysDictType>().eq(SysDictType::getDictType, dictType));
        if (count != null && count > 0) {
            throw new ServiceException("字典类型编码已存在: " + dictType);
        }
        checkStatus(dto.getStatus());
        SysDictType type = new SysDictType();
        type.setDictName(dto.getDictName().trim());
        type.setDictType(dictType);
        type.setStatus(dto.getStatus() == null ? Constants.STATUS_NORMAL : dto.getStatus());
        type.setRemark(dto.getRemark() == null ? "" : dto.getRemark().trim());
        try {
            dictTypeMapper.insert(type);
        } catch (DuplicateKeyException e) {
            // 并发兜底：唯一索引 uk_dict_type 冲突
            throw new ServiceException("字典类型编码已存在: " + dictType);
        }
        return type.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void typeUpdate(Long id, DictTypeDTO dto) {
        SysDictType type = typeDetail(id);
        checkStatus(dto.getStatus());
        String dictType = dto.getDictType().trim();
        if (!dictType.equals(type.getDictType())) {
            Long count = dictTypeMapper.selectCount(new LambdaQueryWrapper<SysDictType>()
                    .eq(SysDictType::getDictType, dictType).ne(SysDictType::getId, id));
            if (count != null && count > 0) {
                throw new ServiceException("字典类型编码已存在: " + dictType);
            }
            // 类型编码变更时，同步更新下属字典数据
            List<SysDictData> dataList = dictDataMapper.selectList(new LambdaQueryWrapper<SysDictData>()
                    .eq(SysDictData::getDictType, type.getDictType()));
            for (SysDictData data : dataList) {
                data.setDictType(dictType);
                dictDataMapper.updateById(data);
            }
        }
        type.setDictName(dto.getDictName().trim());
        type.setDictType(dictType);
        if (dto.getStatus() != null) {
            type.setStatus(dto.getStatus());
        }
        if (dto.getRemark() != null) {
            type.setRemark(dto.getRemark().trim());
        }
        dictTypeMapper.updateById(type);
    }

    @Transactional(rollbackFor = Exception.class)
    public void typeDelete(Long id) {
        SysDictType type = typeDetail(id);
        Long dataCount = dictDataMapper.selectCount(new LambdaQueryWrapper<SysDictData>()
                .eq(SysDictData::getDictType, type.getDictType()));
        if (dataCount != null && dataCount > 0) {
            throw new ServiceException("该字典类型下仍有 " + dataCount + " 条字典数据，不允许删除");
        }
        dictTypeMapper.deleteById(id);
    }

    // ---------------- 字典数据 ----------------

    public PageResult<SysDictData> dataPage(DictDataQuery query) {
        LambdaQueryWrapper<SysDictData> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getDictType())) {
            wrapper.eq(SysDictData::getDictType, query.getDictType().trim());
        }
        if (StringUtils.hasText(query.getDictLabel())) {
            wrapper.like(SysDictData::getDictLabel, query.getDictLabel().trim());
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysDictData::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(SysDictData::getSort).orderByAsc(SysDictData::getId);
        Page<SysDictData> page = dictDataMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        return PageResult.of(page);
    }

    /**
     * 按字典类型取启用的字典项（前端下拉框用）
     */
    public List<SysDictData> dataByType(String dictType) {
        if (!StringUtils.hasText(dictType)) {
            return Collections.emptyList();
        }
        SysDictType type = dictTypeMapper.selectOne(new LambdaQueryWrapper<SysDictType>()
                .eq(SysDictType::getDictType, dictType.trim()).last("LIMIT 1"));
        if (type != null && !Constants.STATUS_NORMAL.equals(type.getStatus())) {
            return Collections.emptyList();
        }
        return dictDataMapper.selectList(new LambdaQueryWrapper<SysDictData>()
                .eq(SysDictData::getDictType, dictType.trim())
                .eq(SysDictData::getStatus, Constants.STATUS_NORMAL)
                .orderByAsc(SysDictData::getSort).orderByAsc(SysDictData::getId));
    }

    public SysDictData dataDetail(Long id) {
        SysDictData data = dictDataMapper.selectById(id);
        if (data == null) {
            throw new ServiceException("字典数据不存在或已删除");
        }
        return data;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long dataAdd(DictDataDTO dto) {
        String dictType = dto.getDictType().trim();
        requireType(dictType);
        checkDataDuplicate(dictType, dto.getDictValue().trim(), null);
        checkStatus(dto.getStatus());
        SysDictData data = new SysDictData();
        data.setDictType(dictType);
        data.setDictLabel(dto.getDictLabel().trim());
        data.setDictValue(dto.getDictValue().trim());
        data.setSort(dto.getSort() == null ? 0 : dto.getSort());
        data.setStatus(dto.getStatus() == null ? Constants.STATUS_NORMAL : dto.getStatus());
        data.setRemark(dto.getRemark() == null ? "" : dto.getRemark().trim());
        try {
            dictDataMapper.insert(data);
        } catch (DuplicateKeyException e) {
            // 并发兜底：唯一索引 uk_dict_data(dict_type, dict_value, deleted) 冲突
            throw new ServiceException("该字典类型下存储值已存在: " + dto.getDictValue().trim());
        }
        return data.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void dataUpdate(Long id, DictDataDTO dto) {
        SysDictData data = dataDetail(id);
        String dictType = dto.getDictType().trim();
        requireType(dictType);
        checkDataDuplicate(dictType, dto.getDictValue().trim(), id);
        checkStatus(dto.getStatus());
        data.setDictType(dictType);
        data.setDictLabel(dto.getDictLabel().trim());
        data.setDictValue(dto.getDictValue().trim());
        if (dto.getSort() != null) {
            data.setSort(dto.getSort());
        }
        if (dto.getStatus() != null) {
            data.setStatus(dto.getStatus());
        }
        if (dto.getRemark() != null) {
            data.setRemark(dto.getRemark().trim());
        }
        try {
            dictDataMapper.updateById(data);
        } catch (DuplicateKeyException e) {
            // 并发兜底：唯一索引 uk_dict_data(dict_type, dict_value, deleted) 冲突
            throw new ServiceException("该字典类型下存储值已存在: " + dto.getDictValue().trim());
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void dataDeleteByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        for (Long id : ids) {
            if (id == null) {
                continue;
            }
            SysDictData data = dataDetail(id);
            try {
                dictDataMapper.deleteById(id);
            } catch (DuplicateKeyException e) {
                // 唯一索引 uk_dict_data(dict_type, dict_value, deleted) 冲突：同值已被软删过一条，
                // 再删一条同值记录会撞上已删除行。此时改用带唯一后缀的值让软删落库，保持“已删除”语义可追溯。
                retireDeletedRow(data);
            }
        }
    }

    /**
     * 软删撞唯一索引时的兜底：改写原记录的值，并带上被软删行的 id 拼接，
     * 使其在 (dict_type, dict_value, deleted=1) 维度上不再冲突。
     * 字典值查询只命中 deleted=0 的行，已删记录不再对外可见，因此该改写不影响业务查询。
     */
    private void retireDeletedRow(SysDictData data) {
        String suffix = "#deleted#" + data.getId();
        String value = data.getDictValue() == null ? "" : data.getDictValue();
        // dict_value 列长 64：超长时截断原值保留后缀，保证拼接后仍可落库
        String newValue = value.length() + suffix.length() > 64
                ? value.substring(0, 64 - suffix.length()) + suffix
                : value + suffix;
        dictDataMapper.updateValueById(data.getId(), newValue);
        dictDataMapper.deleteById(data.getId());
    }

    private SysDictType requireType(String dictType) {
        SysDictType type = dictTypeMapper.selectOne(new LambdaQueryWrapper<SysDictType>()
                .eq(SysDictType::getDictType, dictType).last("LIMIT 1"));
        if (type == null) {
            throw new ServiceException("字典类型不存在: " + dictType);
        }
        return type;
    }

    private void checkDataDuplicate(String dictType, String dictValue, Long excludeId) {
        LambdaQueryWrapper<SysDictData> wrapper = new LambdaQueryWrapper<SysDictData>()
                .eq(SysDictData::getDictType, dictType).eq(SysDictData::getDictValue, dictValue);
        if (excludeId != null) {
            wrapper.ne(SysDictData::getId, excludeId);
        }
        Long count = dictDataMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new ServiceException("该字典类型下存储值已存在: " + dictValue);
        }
    }

    private void checkStatus(Integer status) {
        if (status != null && !Constants.STATUS_NORMAL.equals(status) && !Constants.STATUS_DISABLED.equals(status)) {
            throw new ServiceException("状态值非法");
        }
    }
}
