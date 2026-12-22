package com.example.elderhealthexam.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.ExamItemDTO;
import com.example.elderhealthexam.dto.ExamItemQuery;
import com.example.elderhealthexam.entity.ExamItem;
import com.example.elderhealthexam.entity.ExamPackageItem;
import com.example.elderhealthexam.mapper.ExamItemMapper;
import com.example.elderhealthexam.mapper.ExamPackageItemMapper;
import com.example.elderhealthexam.service.ExamItemService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/**
 * 体检项目字典服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExamItemServiceImpl extends ServiceImpl<ExamItemMapper, ExamItem> implements ExamItemService {

    private final ExamPackageItemMapper packageItemMapper;

    /** 允许的项目分类 */
    private static final List<String> CATEGORIES =
            List.of("基础检查", "化验", "影像", "功能检查", "中医体质");

    @Override
    public Page<ExamItem> pageItem(ExamItemQuery query) {
        LambdaQueryWrapper<ExamItem> wrapper = Wrappers.<ExamItem>lambdaQuery()
                .eq(StringUtils.hasText(query.getItemCategory()),
                        ExamItem::getItemCategory, query.getItemCategory())
                .eq(query.getStatus() != null, ExamItem::getStatus, query.getStatus())
                .eq(query.getNeedFasting() != null, ExamItem::getNeedFasting, query.getNeedFasting())
                .orderByAsc(ExamItem::getSortOrder)
                .orderByAsc(ExamItem::getId);

        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(ExamItem::getItemName, kw)
                    .or().like(ExamItem::getItemCode, kw));
        }
        return page(new Page<>(query.getCurrent(), query.getSize()), wrapper);
    }

    @Override
    public List<ExamItem> listEnabled() {
        return list(Wrappers.<ExamItem>lambdaQuery()
                .eq(ExamItem::getStatus, 1)
                .orderByAsc(ExamItem::getSortOrder));
    }

    @Override
    public ExamItem getDetail(Long id) {
        ExamItem item = getById(id);
        if (item == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检项目不存在");
        }
        return item;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createItem(ExamItemDTO dto) {
        validateCategory(dto.getItemCategory());

        String code = dto.getItemCode();
        if (!StringUtils.hasText(code)) {
            code = "ITEM" + System.currentTimeMillis();
        } else {
            code = code.trim().toUpperCase(Locale.ROOT);
        }
        Long dup = count(Wrappers.<ExamItem>lambdaQuery().eq(ExamItem::getItemCode, code));
        if (dup != null && dup > 0) {
            throw new BusinessException(ResultCode.DATA_DUPLICATE, "项目编码已存在：" + code);
        }

        ExamItem entity = new ExamItem();
        BeanUtils.copyProperties(dto, entity);
        entity.setId(null);
        entity.setItemCode(code);
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
        if (entity.getPrice() == null) {
            entity.setPrice(BigDecimal.ZERO);
        }
        if (entity.getDuration() == null) {
            entity.setDuration(10);
        }
        if (entity.getNeedFasting() == null) {
            entity.setNeedFasting(0);
        }
        if (entity.getSortOrder() == null) {
            entity.setSortOrder(0);
        }
        if (!StringUtils.hasText(entity.getItemCategory())) {
            entity.setItemCategory("基础检查");
        }
        entity.setDeleted(0);
        save(entity);
        log.info("新增体检项目, id={}, code={}, name={}", entity.getId(), code, entity.getItemName());
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateItem(ExamItemDTO dto) {
        if (dto.getId() == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "修改时必须传入项目 ID");
        }
        ExamItem existing = getById(dto.getId());
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检项目不存在");
        }
        validateCategory(dto.getItemCategory());

        if (StringUtils.hasText(dto.getItemCode())) {
            String code = dto.getItemCode().trim().toUpperCase(Locale.ROOT);
            Long dup = count(Wrappers.<ExamItem>lambdaQuery()
                    .eq(ExamItem::getItemCode, code)
                    .ne(ExamItem::getId, dto.getId()));
            if (dup != null && dup > 0) {
                throw new BusinessException(ResultCode.DATA_DUPLICATE, "项目编码已被占用：" + code);
            }
            dto.setItemCode(code);
        }

        ExamItem update = new ExamItem();
        BeanUtils.copyProperties(dto, update);
        update.setId(dto.getId());
        updateById(update);
        log.info("修改体检项目, id={}", dto.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, Integer status) {
        ExamItem existing = getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检项目不存在");
        }
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "状态取值只能是 0（停用）或 1（启用）");
        }
        ExamItem update = new ExamItem();
        update.setId(id);
        update.setStatus(status);
        updateById(update);
        log.info("变更体检项目状态, id={}, status={}", id, status);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteItem(Long id) {
        ExamItem existing = getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检项目不存在");
        }
        // 被套餐引用的项目不能删除，否则套餐内容会缺失
        Long used = packageItemMapper.selectCount(Wrappers.<ExamPackageItem>lambdaQuery()
                .eq(ExamPackageItem::getItemId, id));
        if (used != null && used > 0) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "该项目已被 " + used + " 个套餐引用，无法删除。如需下架请改用「停用」。");
        }
        removeById(id);
        log.info("删除体检项目, id={}", id);
    }

    /** 分类合法性 */
    private void validateCategory(String category) {
        if (StringUtils.hasText(category) && !CATEGORIES.contains(category)) {
            throw new BusinessException(ResultCode.PARAM_ERROR,
                    "项目分类不合法，可选值：" + String.join(" / ", CATEGORIES));
        }
    }
}
