package com.example.elderhealthexam.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.example.elderhealthexam.dto.ExamPackageDTO;
import com.example.elderhealthexam.dto.PageQuery;
import com.example.elderhealthexam.entity.ExamPackage;
import com.example.elderhealthexam.vo.ExamPackageDetailVO;

import java.util.List;

/**
 * 体检套餐服务。
 */
public interface ExamPackageService extends IService<ExamPackage> {

    /**
     * 分页查询套餐。
     *
     * @param query  分页与关键字
     * @param status 状态过滤（1-启用，0-停用），null 表示不过滤
     * @return 分页结果
     */
    Page<ExamPackage> pagePackage(PageQuery query, Integer status);

    /**
     * 查询所有启用中的套餐（供预约下拉选择）。
     */
    List<ExamPackage> listEnabled();

    /**
     * 套餐详情。
     */
    ExamPackage getDetail(Long id);

    /**
     * 套餐详情（含结构化的项目清单）。
     *
     * <p>通过套餐-项目关联表联查体检项目字典，返回项目列表、
     * 项目数量与按单项累加的总价，用于前端展示套餐内容。</p>
     *
     * @param id 套餐 ID
     * @return 含项目清单的详情
     */
    ExamPackageDetailVO getDetailWithItems(Long id);

    /**
     * 查询套餐包含的项目清单。
     *
     * @param packageId 套餐 ID
     * @return 项目明细列表（按套餐内顺序）
     */
    List<com.example.elderhealthexam.vo.PackageItemVO> listPackageItems(Long packageId);

    /**
     * 重建套餐的项目组成。
     *
     * <p>采用「先删后插」的方式原子替换关联记录，保证并发下不会出现半更新状态。</p>
     *
     * @param packageId 套餐 ID
     * @param itemIds   项目 ID 列表；null 表示不修改，空数组表示清空
     */
    void savePackageItems(Long packageId, List<Long> itemIds);

    /**
     * 新增套餐。
     */
    Long createPackage(ExamPackageDTO dto);

    /**
     * 修改套餐。
     */
    void updatePackage(ExamPackageDTO dto);

    /**
     * 启用 / 停用套餐。
     *
     * @param id     套餐 ID
     * @param status 1-启用，0-停用
     */
    void changeStatus(Long id, Integer status);

    /**
     * 删除套餐（逻辑删除）。已被预约引用的套餐不允许删除。
     */
    void deletePackage(Long id);
}
