package com.example.elderhealthexam.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.ElderlyDTO;
import com.example.elderhealthexam.dto.ElderlyQuery;
import com.example.elderhealthexam.entity.Appointment;
import com.example.elderhealthexam.entity.Elderly;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.mapper.AppointmentMapper;
import com.example.elderhealthexam.mapper.ElderlyMapper;
import com.example.elderhealthexam.mapper.UserMapper;
import com.example.elderhealthexam.service.ElderlyService;
import com.example.elderhealthexam.utils.DesensitizeUtils;
import com.example.elderhealthexam.utils.SecurityUtils;
import com.example.elderhealthexam.vo.ElderlyVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 老人档案服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ElderlyServiceImpl extends ServiceImpl<ElderlyMapper, Elderly> implements ElderlyService {

    private final AppointmentMapper appointmentMapper;
    private final UserMapper userMapper;

    /** 性别文本 */
    private static String genderLabel(Integer gender) {
        if (gender == null) {
            return "未知";
        }
        return gender == 1 ? "男" : gender == 2 ? "女" : "未知";
    }

    /** 行动能力文本 */
    private static String mobilityLabel(Integer mobility) {
        if (mobility == null) {
            return "未知";
        }
        return switch (mobility) {
            case 1 -> "自理";
            case 2 -> "半失能";
            case 3 -> "失能";
            default -> "未知";
        };
    }

    /** 由出生日期计算年龄 */
    private static Integer calcAge(LocalDate birthDate) {
        if (birthDate == null) {
            return null;
        }
        return Period.between(birthDate, LocalDate.now()).getYears();
    }

    @Override
    public Page<ElderlyVO> pageElderly(ElderlyQuery query) {
        LambdaQueryWrapper<Elderly> wrapper = Wrappers.<Elderly>lambdaQuery()
                .like(StringUtils.hasText(query.getName()), Elderly::getName, query.getName())
                .like(StringUtils.hasText(query.getPhone()), Elderly::getPhone, query.getPhone())
                .eq(query.getCommunityId() != null, Elderly::getCommunityId, query.getCommunityId())
                .eq(query.getMobility() != null, Elderly::getMobility, query.getMobility())
                .orderByDesc(Elderly::getId);

        // 关键字：同时匹配姓名与电话
        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(Elderly::getName, kw).or().like(Elderly::getPhone, kw));
        }

        // 数据权限：老人/家属只能看自己名下的档案
        if (!SecurityUtils.isAdmin()) {
            Long currentUserId = SecurityUtils.getCurrentUserId();
            wrapper.eq(Elderly::getUserId, currentUserId);
        }

        Page<Elderly> entityPage = page(new Page<>(query.getCurrent(), query.getSize()), wrapper);
        return toVoPage(entityPage);
    }

    /**
     * 把实体分页转换为 VO 分页，并批量补充账号名、预约次数等关联信息。
     */
    private Page<ElderlyVO> toVoPage(Page<Elderly> entityPage) {
        Page<ElderlyVO> voPage = new Page<>(entityPage.getCurrent(), entityPage.getSize(), entityPage.getTotal());
        List<Elderly> records = entityPage.getRecords();
        if (records.isEmpty()) {
            voPage.setRecords(Collections.emptyList());
            return voPage;
        }

        List<Long> elderlyIds = records.stream().map(Elderly::getId).toList();
        List<Long> userIds = records.stream().map(Elderly::getUserId).filter(Objects::nonNull).distinct().toList();

        // 批量查询预约数据，避免 N+1
        List<Appointment> appointments = appointmentMapper.selectList(
                Wrappers.<Appointment>lambdaQuery().in(Appointment::getElderlyId, elderlyIds));
        Map<Long, List<Appointment>> appointmentsByElderly = appointments.stream()
                .collect(Collectors.groupingBy(Appointment::getElderlyId));
        // 批量查询账号名
        Map<Long, String> usernameById = userIds.isEmpty()
                ? Collections.emptyMap()
                : userMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, SysUser::getUsername, (a, b) -> a));

        List<ElderlyVO> voList = records.stream().map(e -> {
            ElderlyVO vo = new ElderlyVO();
            BeanUtils.copyProperties(e, vo);
            vo.setGenderLabel(genderLabel(e.getGender()));
            vo.setMobilityLabel(mobilityLabel(e.getMobility()));
            vo.setAge(calcAge(e.getBirthDate()));
            vo.setUsername(e.getUserId() == null ? null : usernameById.get(e.getUserId()));

            // 身份证号属于高敏感个人信息，仅系统管理员可见明文，
            // 其余角色（含社区管理员、医护、家属）一律掩码。
            if (!SecurityUtils.isSysAdmin()) {
                vo.setIdCard(DesensitizeUtils.maskIdCard(e.getIdCard()));
            }

            List<Appointment> list = appointmentsByElderly.getOrDefault(e.getId(), Collections.emptyList());
            vo.setAppointmentCount((long) list.size());
            vo.setLastAppointmentTime(list.stream()
                    .map(Appointment::getAppointmentTime)
                    .filter(Objects::nonNull)
                    .max(LocalDateTime::compareTo)
                    .orElse(null));
            return vo;
        }).collect(Collectors.toList());

        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    public ElderlyVO getElderlyDetail(Long id) {
        Elderly elderly = getById(id);
        if (elderly == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "老人档案不存在");
        }
        // 数据权限：非管理员只能看自己名下档案
        if (!SecurityUtils.isAdmin()) {
            Long currentUserId = SecurityUtils.getCurrentUserId();
            if (!Objects.equals(elderly.getUserId(), currentUserId)) {
                throw new BusinessException(ResultCode.FORBIDDEN, "无权查看该老人档案");
            }
        }
        Page<Elderly> single = new Page<>(1, 1);
        single.setRecords(List.of(elderly));
        return toVoPage(single).getRecords().get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createElderly(ElderlyDTO dto) {
        // 只有管理员可以代建档案；老人/家属建档时自动绑定到自己账号
        Elderly elderly = new Elderly();
        BeanUtils.copyProperties(dto, elderly);
        elderly.setId(null);

        if (!SecurityUtils.isAdmin()) {
            // 老人/家属：强制绑定到自己账号，防止越权给他人建档
            elderly.setUserId(SecurityUtils.getCurrentUserId());
        } else if (dto.getUserId() != null) {
            // 管理员指定了关联账号：校验该账号存在
            SysUser user = userMapper.selectById(dto.getUserId());
            if (user == null) {
                throw new BusinessException(ResultCode.DATA_NOT_EXIST, "关联的登录账号不存在");
            }
        }

        // 防止同名同电话重复建档
        Long dup = count(Wrappers.<Elderly>lambdaQuery()
                .eq(Elderly::getName, dto.getName())
                .eq(StringUtils.hasText(dto.getPhone()), Elderly::getPhone, dto.getPhone()));
        if (dup != null && dup > 0) {
            throw new BusinessException(ResultCode.DATA_DUPLICATE, "已存在同名且同电话的老人档案");
        }

        elderly.setDeleted(0);
        save(elderly);
        log.info("新增老人档案, id={}, name={}", elderly.getId(), elderly.getName());
        return elderly.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateElderly(ElderlyDTO dto) {
        if (dto.getId() == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "修改时必须传入档案 ID");
        }
        Elderly existing = getById(dto.getId());
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "老人档案不存在");
        }
        if (!SecurityUtils.isAdmin()) {
            Long currentUserId = SecurityUtils.getCurrentUserId();
            if (!Objects.equals(existing.getUserId(), currentUserId)) {
                throw new BusinessException(ResultCode.FORBIDDEN, "无权修改该老人档案");
            }
        }

        Elderly update = new Elderly();
        BeanUtils.copyProperties(dto, update);
        // 不允许通过档案接口改动归属账号，避免越权
        update.setUserId(null);
        update.setId(dto.getId());

        updateById(update);
        log.info("修改老人档案, id={}", dto.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteElderly(Long id) {
        Elderly existing = getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "老人档案不存在");
        }
        // 存在未完成的预约时不允许删除，避免脏数据
        Long activeCount = appointmentMapper.selectCount(Wrappers.<Appointment>lambdaQuery()
                .eq(Appointment::getElderlyId, id)
                .notIn(Appointment::getStatus, Appointment.Status.FINISHED.getCode(), Appointment.Status.CANCELLED.getCode()));
        if (activeCount != null && activeCount > 0) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "该老人存在 " + activeCount + " 个未完成的预约，无法删除");
        }

        removeById(id);
        log.info("删除老人档案, id={}", id);
    }

    @Override
    public List<Elderly> listMine() {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId == null) {
            return Collections.emptyList();
        }
        return list(Wrappers.<Elderly>lambdaQuery()
                .eq(Elderly::getUserId, currentUserId)
                .orderByDesc(Elderly::getId));
    }

    @Override
    public Elderly resolveForAppointment(Long elderlyId) {
        // 未指定：自动取当前用户档案
        if (elderlyId == null) {
            List<Elderly> mine = listMine();
            if (mine.isEmpty()) {
                throw new BusinessException(ResultCode.DATA_NOT_EXIST,
                        "您还没有老人档案，请先完善档案信息后再预约");
            }
            return mine.get(0);
        }

        Elderly elderly = getById(elderlyId);
        if (elderly == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "老人档案不存在");
        }
        // 老人/家属只能为自己名下的老人下单
        if (!SecurityUtils.isAdmin()) {
            Long currentUserId = SecurityUtils.getCurrentUserId();
            if (!Objects.equals(elderly.getUserId(), currentUserId)) {
                throw new BusinessException(ResultCode.FORBIDDEN, "只能为本人或本人名下的老人预约");
            }
        }
        return elderly;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeOwner(Long elderlyId, Long newOwnerUserId) {
        if (!SecurityUtils.isAdmin()) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有管理员可以变更档案归属");
        }
        Elderly elderly = getById(elderlyId);
        if (elderly == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "老人档案不存在");
        }

        if (newOwnerUserId == null) {
            // 解绑：改为无人认领的档案（只有管理员可见）。
            // 注意：updateById 会忽略 null 字段，因此必须用 UpdateWrapper 显式置空。
            update(Wrappers.<Elderly>lambdaUpdate()
                    .eq(Elderly::getId, elderlyId)
                    .set(Elderly::getUserId, null));
            log.info("解绑老人档案归属, elderlyId={}, 原归属={}", elderlyId, elderly.getUserId());
            return;
        }

        // 改绑：目标账号必须存在且为「老人/家属」角色
        SysUser owner = userMapper.selectById(newOwnerUserId);
        if (owner == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "目标账号不存在");
        }
        if (!SecurityUtils.ROLE_ELDER.equals(owner.getRole())) {
            throw new BusinessException(ResultCode.PARAM_ERROR,
                    "只能绑定到「老人/家属」角色的账号，当前为：" + owner.getRole());
        }

        Elderly update = new Elderly();
        update.setId(elderlyId);
        update.setUserId(newOwnerUserId);
        updateById(update);
        log.info("变更老人档案归属, elderlyId={}, {} -> {}", elderlyId, elderly.getUserId(), newOwnerUserId);
    }
}
