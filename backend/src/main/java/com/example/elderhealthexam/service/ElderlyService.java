package com.example.elderhealthexam.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.example.elderhealthexam.dto.ElderlyDTO;
import com.example.elderhealthexam.dto.ElderlyQuery;
import com.example.elderhealthexam.entity.Elderly;
import com.example.elderhealthexam.vo.ElderlyVO;

import java.util.List;

/**
 * 老人档案服务。
 */
public interface ElderlyService extends IService<Elderly> {

    /**
     * 分页查询老人档案。
     *
     * <p>数据权限：管理员可查看全部；老人/家属只能查看自己名下的档案。</p>
     *
     * @param query 查询条件
     * @return 分页结果
     */
    Page<ElderlyVO> pageElderly(ElderlyQuery query);

    /**
     * 查询老人档案详情。
     *
     * @param id 档案 ID
     * @return 详情，含年龄、预约次数等计算字段
     */
    ElderlyVO getElderlyDetail(Long id);

    /**
     * 新增老人档案。
     *
     * @param dto 档案参数
     * @return 新档案 ID
     */
    Long createElderly(ElderlyDTO dto);

    /**
     * 修改老人档案。
     *
     * @param dto 档案参数（必须含 id）
     */
    void updateElderly(ElderlyDTO dto);

    /**
     * 删除老人档案（逻辑删除）。
     *
     * @param id 档案 ID
     */
    void deleteElderly(Long id);

    /**
     * 查询当前登录用户名下的老人档案（老人/家属下单时使用）。
     *
     * @return 档案列表
     */
    List<Elderly> listMine();

    /**
     * 校验并返回可用于下单的老人档案。
     *
     * <p>若指定了 elderlyId 则校验其存在性与归属；未指定则自动取当前用户档案。</p>
     *
     * @param elderlyId 老人档案 ID，可为 null
     * @return 老人档案
     */
    Elderly resolveForAppointment(Long elderlyId);

    /**
     * 变更老人档案的归属账号（仅管理员可用）。
     *
     * <p>用于纠正错误的档案绑定。例如某份客户档案被误绑到某个家属账号上，
     * 导致该家属能看到这份本不属于自己的档案——管理员可通过本方法解绑或改绑。</p>
     *
     * @param elderlyId      老人档案 ID
     * @param newOwnerUserId 新的归属账号 ID；传 null 表示解绑（改为无人认领）
     */
    void changeOwner(Long elderlyId, Long newOwnerUserId);
}
