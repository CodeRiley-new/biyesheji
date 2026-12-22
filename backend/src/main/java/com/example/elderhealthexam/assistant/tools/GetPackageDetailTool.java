package com.example.elderhealthexam.assistant.tools;

import com.example.elderhealthexam.assistant.agent.Tool;
import com.example.elderhealthexam.assistant.agent.ToolContext;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.entity.ExamPackage;
import com.example.elderhealthexam.service.ExamPackageService;
import com.example.elderhealthexam.vo.ExamPackageDetailVO;
import com.example.elderhealthexam.vo.PackageItemVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 工具：查询套餐详情与项目清单。
 */
@Component
@RequiredArgsConstructor
public class GetPackageDetailTool implements Tool {

    private final ExamPackageService examPackageService;

    @Override
    public String name() {
        return "getPackageDetail";
    }

    @Override
    public String description() {
        return "根据套餐编号查询体检套餐详情和项目清单。套餐不存在或已停用时返回错误。";
    }

    @Override
    public String label() {
        return "正在查询套餐详情";
    }

    @Override
    public String endLabel() {
        return "已查询套餐详情";
    }

    @Override
    public Set<String> allowedRoles() {
        return Set.of("ELDER");
    }

    @Override
    public Map<String, Object> parametersSchema() {
        Map<String, Object> packageId = new LinkedHashMap<>();
        packageId.put("type", "integer");
        packageId.put("description", "体检套餐编号");

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("packageId", packageId);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of("packageId"));
        return schema;
    }

    @Override
    public Object execute(ToolContext context, Map<String, Object> args) {
        Long packageId = ToolArgs.getLong(args, "packageId");
        if (packageId == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请提供体检套餐编号");
        }
        ExamPackage pkg = examPackageService.getById(packageId);
        if (pkg == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检套餐不存在");
        }
        if (pkg.getStatus() == null || pkg.getStatus() != 1) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "该体检套餐已停用，无法预约");
        }

        ExamPackageDetailVO detail = examPackageService.getDetailWithItems(packageId);
        List<Map<String, Object>> items = new ArrayList<>();
        if (detail != null && detail.getItemList() != null) {
            for (PackageItemVO item : detail.getItemList()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("itemName", item.getItemName());
                row.put("itemCategory", item.getItemCategory());
                row.put("needFasting", item.getNeedFasting());
                row.put("duration", item.getDuration());
                items.add(row);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", detail == null ? pkg.getId() : detail.getId());
        result.put("packageName", detail == null ? pkg.getPackageName() : detail.getPackageName());
        result.put("price", detail == null ? pkg.getPrice() : detail.getPrice());
        result.put("description", detail == null ? pkg.getDescription() : detail.getDescription());
        result.put("items", items);
        return result;
    }
}
