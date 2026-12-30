package com.example.permission.modules.system.dict.controller;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.core.R;
import com.example.permission.modules.system.dict.dto.DictDataDTO;
import com.example.permission.modules.system.dict.dto.DictDataQuery;
import com.example.permission.modules.system.dict.dto.DictTypeDTO;
import com.example.permission.modules.system.dict.dto.DictTypeQuery;
import com.example.permission.modules.system.dict.entity.SysDictData;
import com.example.permission.modules.system.dict.entity.SysDictType;
import com.example.permission.modules.system.dict.service.DictService;
import com.example.permission.modules.system.log.aspect.OperLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Tag(name = "07-字典管理")
@RestController
@RequestMapping("/system")
@RequiredArgsConstructor
public class DictController {

    private final DictService dictService;

    // ---------------- 字典类型 ----------------

    @Operation(summary = "字典类型分页")
    @PreAuthorize("@ss.hasPermi('system:dict:list')")
    @GetMapping("/dict-types")
    public R<PageResult<SysDictType>> typePage(@Validated DictTypeQuery query) {
        return R.ok(dictService.typePage(query));
    }

    @Operation(summary = "字典类型下拉选项")
    @PreAuthorize("@ss.hasPermi('system:dict:list')")
    @GetMapping("/dict-types/options")
    public R<List<SysDictType>> typeOptions() {
        return R.ok(dictService.typeOptions());
    }

    @Operation(summary = "字典类型详情")
    @PreAuthorize("@ss.hasPermi('system:dict:query')")
    @GetMapping("/dict-types/{id}")
    public R<SysDictType> typeDetail(@PathVariable Long id) {
        return R.ok(dictService.typeDetail(id));
    }

    @Operation(summary = "新增字典类型")
    @PreAuthorize("@ss.hasPermi('system:dict:add')")
    @OperLog(title = "字典管理", businessType = Constants.BUSINESS_INSERT)
    @PostMapping("/dict-types")
    public R<Long> typeAdd(@Validated @RequestBody DictTypeDTO dto) {
        return R.ok(dictService.typeAdd(dto));
    }

    @Operation(summary = "修改字典类型")
    @PreAuthorize("@ss.hasPermi('system:dict:edit')")
    @OperLog(title = "字典管理", businessType = Constants.BUSINESS_UPDATE)
    @PutMapping("/dict-types/{id}")
    public R<Void> typeUpdate(@PathVariable Long id, @Validated @RequestBody DictTypeDTO dto) {
        dictService.typeUpdate(id, dto);
        return R.ok();
    }

    @Operation(summary = "删除字典类型")
    @PreAuthorize("@ss.hasPermi('system:dict:remove')")
    @OperLog(title = "字典管理", businessType = Constants.BUSINESS_DELETE)
    @DeleteMapping("/dict-types/{id}")
    public R<Void> typeDelete(@PathVariable Long id) {
        dictService.typeDelete(id);
        return R.ok();
    }

    // ---------------- 字典数据 ----------------

    @Operation(summary = "字典数据分页")
    @PreAuthorize("@ss.hasPermi('system:dict:list')")
    @GetMapping("/dict-data")
    public R<PageResult<SysDictData>> dataPage(@Validated DictDataQuery query) {
        return R.ok(dictService.dataPage(query));
    }

    @Operation(summary = "按类型取字典项（登录即可访问，供前端下拉框）")
    @GetMapping("/dict-data/type/{dictType}")
    public R<List<SysDictData>> dataByType(@PathVariable String dictType) {
        return R.ok(dictService.dataByType(dictType));
    }

    @Operation(summary = "字典数据详情")
    @PreAuthorize("@ss.hasPermi('system:dict:query')")
    @GetMapping("/dict-data/{id}")
    public R<SysDictData> dataDetail(@PathVariable Long id) {
        return R.ok(dictService.dataDetail(id));
    }

    @Operation(summary = "新增字典数据")
    @PreAuthorize("@ss.hasPermi('system:dict:add')")
    @OperLog(title = "字典管理", businessType = Constants.BUSINESS_INSERT)
    @PostMapping("/dict-data")
    public R<Long> dataAdd(@Validated @RequestBody DictDataDTO dto) {
        return R.ok(dictService.dataAdd(dto));
    }

    @Operation(summary = "修改字典数据")
    @PreAuthorize("@ss.hasPermi('system:dict:edit')")
    @OperLog(title = "字典管理", businessType = Constants.BUSINESS_UPDATE)
    @PutMapping("/dict-data/{id}")
    public R<Void> dataUpdate(@PathVariable Long id, @Validated @RequestBody DictDataDTO dto) {
        dictService.dataUpdate(id, dto);
        return R.ok();
    }

    @Operation(summary = "删除字典数据（逗号分隔ID）")
    @PreAuthorize("@ss.hasPermi('system:dict:remove')")
    @OperLog(title = "字典管理", businessType = Constants.BUSINESS_DELETE)
    @DeleteMapping("/dict-data/{ids}")
    public R<Void> dataDelete(@PathVariable String ids) {
        dictService.dataDeleteByIds(parseIds(ids));
        return R.ok();
    }

    private List<Long> parseIds(String ids) {
        List<Long> list = new ArrayList<>();
        if (ids == null || ids.trim().isEmpty()) {
            return list;
        }
        Arrays.stream(ids.split(",")).map(String::trim).filter(s -> !s.isEmpty()).forEach(s -> {
            try {
                list.add(Long.valueOf(s));
            } catch (NumberFormatException ignored) {
            }
        });
        return list;
    }
}
