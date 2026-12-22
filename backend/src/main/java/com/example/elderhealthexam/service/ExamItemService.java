package com.example.elderhealthexam.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.example.elderhealthexam.dto.ExamItemDTO;
import com.example.elderhealthexam.dto.ExamItemQuery;
import com.example.elderhealthexam.entity.ExamItem;

import java.util.List;

/**
 * 体检项目字典服务。
 */
public interface ExamItemService extends IService<ExamItem> {

    /** 分页查询项目 */
    Page<ExamItem> pageItem(ExamItemQuery query);

    /** 查询启用中的项目（供套餐配置选择） */
    List<ExamItem> listEnabled();

    /** 项目详情 */
    ExamItem getDetail(Long id);

    /** 新增项目 */
    Long createItem(ExamItemDTO dto);

    /** 修改项目 */
    void updateItem(ExamItemDTO dto);

    /** 启用 / 停用项目 */
    void changeStatus(Long id, Integer status);

    /** 删除项目（被套餐引用时拒绝，建议改用停用） */
    void deleteItem(Long id);
}
