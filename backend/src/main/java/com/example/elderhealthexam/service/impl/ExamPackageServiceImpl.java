package com.example.elderhealthexam.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.ExamPackageDTO;
import com.example.elderhealthexam.dto.PageQuery;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.entity.ExamItem;
import com.example.elderhealthexam.entity.ExamPackage;
import com.example.elderhealthexam.entity.ExamPackageItem;
import com.example.elderhealthexam.mapper.AppointmentMapper;
import com.example.elderhealthexam.mapper.ExamItemMapper;
import com.example.elderhealthexam.mapper.ExamPackageItemMapper;
import com.example.elderhealthexam.mapper.ExamPackageMapper;
import com.example.elderhealthexam.service.ExamPackageService;
import com.example.elderhealthexam.vo.ExamPackageDetailVO;
import com.example.elderhealthexam.vo.PackageItemVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 体检套餐服务实现。
 *
 * <p>套餐与体检项目是多对多关系：套餐表存基础信息，
 * 套餐-项目关联表存组成，项目字典表存项目本身的属性。
 * 本服务负责三者之间的一致性维护。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExamPackageServiceImpl extends ServiceImpl<ExamPackageMapper, ExamPackage>
        implements ExamPackageService {

    private final AppointmentMapper appointmentMapper;
    private final ExamPackageItemMapper packageItemMapper;
    private final ExamItemMapper examItemMapper;

    @Override
    public Page<ExamPackage> pagePackage(PageQuery query, Integer status) {
        LambdaQueryWrapper<ExamPackage> wrapper = Wrappers.<ExamPackage>lambdaQuery()
                .eq(status != null, ExamPackage::getStatus, status)
                .orderByAsc(ExamPackage::getPrice)
                .orderByDesc(ExamPackage::getId);

        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(ExamPackage::getPackageName, kw)
                    .or().like(ExamPackage::getPackageCode, kw)
                    .or().like(ExamPackage::getTargetCrowd, kw));
        }

        return page(new Page<>(query.getCurrent(), query.getSize()), wrapper);
    }

    @Override
    public List<ExamPackage> listEnabled() {
        return list(Wrappers.<ExamPackage>lambdaQuery()
                .eq(ExamPackage::getStatus, 1)
                .orderByAsc(ExamPackage::getPrice));
    }

    @Override
    public ExamPackage getDetail(Long id) {
        ExamPackage pkg = getById(id);
        if (pkg == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检套餐不存在");
        }
        return pkg;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPackage(ExamPackageDTO dto) {
        ExamPackage entity = new ExamPackage();
        BeanUtils.copyProperties(dto, entity);
        entity.setId(null);

        // 套餐编码：未填则自动生成
        String code = dto.getPackageCode();
        if (!StringUtils.hasText(code)) {
            code = "PKG" + System.currentTimeMillis();
        } else {
            code = code.trim().toUpperCase(Locale.ROOT);
        }
        Long dupCode = count(Wrappers.<ExamPackage>lambdaQuery().eq(ExamPackage::getPackageCode, code));
        if (dupCode != null && dupCode > 0) {
            throw new BusinessException(ResultCode.DATA_DUPLICATE, "套餐编码已存在：" + code);
        }
        entity.setPackageCode(code);

        Long dupName = count(Wrappers.<ExamPackage>lambdaQuery().eq(ExamPackage::getPackageName, dto.getPackageName()));
        if (dupName != null && dupName > 0) {
            throw new BusinessException(ResultCode.DATA_DUPLICATE, "套餐名称已存在：" + dto.getPackageName());
        }

        // 默认值兜底
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
        if (entity.getPrice() == null) {
            entity.setPrice(java.math.BigDecimal.ZERO);
        }
        if (entity.getDuration() == null) {
            entity.setDuration(60);
        }
        entity.setDeleted(0);

        save(entity);

        // 保存套餐-项目关联（多对多）
        savePackageItems(entity.getId(), dto.getItemIds());

        log.info("新增体检套餐, id={}, name={}, code={}, 项目数={}",
                entity.getId(), entity.getPackageName(), code,
                dto.getItemIds() == null ? 0 : dto.getItemIds().size());
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePackage(ExamPackageDTO dto) {
        if (dto.getId() == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "修改时必须传入套餐 ID");
        }
        ExamPackage existing = getById(dto.getId());
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检套餐不存在");
        }

        // 编码唯一性校验（若发生变更）
        if (StringUtils.hasText(dto.getPackageCode())) {
            String code = dto.getPackageCode().trim().toUpperCase(Locale.ROOT);
            Long dup = count(Wrappers.<ExamPackage>lambdaQuery()
                    .eq(ExamPackage::getPackageCode, code)
                    .ne(ExamPackage::getId, dto.getId()));
            if (dup != null && dup > 0) {
                throw new BusinessException(ResultCode.DATA_DUPLICATE, "套餐编码已被其他套餐占用：" + code);
            }
            dto.setPackageCode(code);
        }

        ExamPackage update = new ExamPackage();
        BeanUtils.copyProperties(dto, update);
        update.setId(dto.getId());
        updateById(update);

        // 项目组成为 null 时保持原样，避免只想改名称却把项目清空
        savePackageItems(dto.getId(), dto.getItemIds());

        log.info("修改体检套餐, id={}, 项目是否重建={}", dto.getId(), dto.getItemIds() != null);
    }

    // ==================== 套餐-项目关联 ====================

    @Override
    public ExamPackageDetailVO getDetailWithItems(Long id) {
        ExamPackage pkg = getDetail(id);
        ExamPackageDetailVO vo = new ExamPackageDetailVO();
        BeanUtils.copyProperties(pkg, vo);

        List<PackageItemVO> items = listPackageItems(id);
        vo.setItemList(items);
        vo.setItemCount(items.size());
        // 按单项价格累加，便于与套餐价对比
        vo.setItemsTotalPrice(items.stream()
                .map(i -> i.getPrice() == null ? BigDecimal.ZERO : i.getPrice())
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        return vo;
    }

    @Override
    public List<PackageItemVO> listPackageItems(Long packageId) {
        if (packageId == null) {
            return Collections.emptyList();
        }
        List<ExamPackageItem> relations = packageItemMapper.selectList(
                Wrappers.<ExamPackageItem>lambdaQuery()
                        .eq(ExamPackageItem::getPackageId, packageId)
                        .orderByAsc(ExamPackageItem::getSortOrder));
        if (relations.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> itemIds = relations.stream().map(ExamPackageItem::getItemId).distinct().toList();
        Map<Long, ExamItem> itemById = examItemMapper.selectBatchIds(itemIds).stream()
                .collect(Collectors.toMap(ExamItem::getId, i -> i, (a, b) -> a));

        return relations.stream().map(rel -> {
            PackageItemVO vo = new PackageItemVO();
            vo.setId(rel.getId());
            vo.setItemId(rel.getItemId());
            vo.setQuantity(rel.getQuantity());
            vo.setIsRequired(rel.getIsRequired());
            vo.setSortOrder(rel.getSortOrder());

            ExamItem item = itemById.get(rel.getItemId());
            if (item != null) {
                vo.setItemCode(item.getItemCode());
                vo.setItemName(item.getItemName());
                vo.setItemCategory(item.getItemCategory());
                vo.setUnit(item.getUnit());
                vo.setReferenceRange(item.getReferenceRange());
                vo.setPrice(item.getPrice());
                vo.setDuration(item.getDuration());
                vo.setNeedFasting(item.getNeedFasting());
            }
            return vo;
        }).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void savePackageItems(Long packageId, List<Long> itemIds) {
        // null 表示不修改项目组成
        if (itemIds == null) {
            return;
        }
        // 先物理删除旧关联，再插入新关联，保证替换的原子性。
        // 用物理删除而非逻辑删除：关联表无需保留历史，且逻辑删除会在
        // 重复「先删后插」时触发唯一键冲突。
        packageItemMapper.physicalDeleteByPackageId(packageId);

        if (itemIds.isEmpty()) {
            log.info("清空套餐项目, packageId={}", packageId);
            return;
        }

        // 去重并剔除不存在的项目
        List<Long> distinctIds = itemIds.stream().distinct().toList();
        Map<Long, ExamItem> existing = examItemMapper.selectBatchIds(distinctIds).stream()
                .collect(Collectors.toMap(ExamItem::getId, i -> i));
        List<Long> missing = distinctIds.stream().filter(id -> !existing.containsKey(id)).toList();
        if (!missing.isEmpty()) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "以下体检项目不存在：" + missing);
        }

        int order = 10;
        for (Long itemId : distinctIds) {
            ExamPackageItem rel = new ExamPackageItem();
            rel.setPackageId(packageId);
            rel.setItemId(itemId);
            rel.setQuantity(1);
            rel.setIsRequired(1);
            rel.setSortOrder(order);
            rel.setDeleted(0);
            packageItemMapper.insert(rel);
            order += 10;
        }
        log.info("重建套餐项目关联, packageId={}, 项目数={}", packageId, distinctIds.size());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, Integer status) {
        ExamPackage existing = getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检套餐不存在");
        }
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "状态取值只能是 0（停用）或 1（启用）");
        }
        ExamPackage update = new ExamPackage();
        update.setId(id);
        update.setStatus(status);
        updateById(update);
        log.info("变更套餐状态, id={}, status={}", id, status);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePackage(Long id) {
        ExamPackage existing = getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "体检套餐不存在");
        }
        // 已被预约引用的套餐不能删除，否则历史单据失去可读性
        Long used = appointmentMapper.selectCount(Wrappers.<Appointment>lambdaQuery()
                .eq(Appointment::getPackageId, id));
        if (used != null && used > 0) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "该套餐已被 " + used + " 条预约引用，无法删除。如需下架请改用「停用」。");
        }
        removeById(id);
        log.info("删除体检套餐, id={}", id);
    }
}
