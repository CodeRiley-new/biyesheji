package com.example.elderhealthexam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.elderhealthexam.entity.ExamPackageItem;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 套餐-项目关联 Mapper。
 */
@Mapper
public interface ExamPackageItemMapper extends BaseMapper<ExamPackageItem> {

    /**
     * 物理删除某套餐的全部项目关联。
     *
     * <p>关联表是纯关系数据，不保留历史。若使用 MyBatis-Plus 的逻辑删除，
     * 每次「先删后插」都会留下 deleted=1 的行，与下一次软删除产生唯一键冲突
     * （Duplicate entry 'x-y-1'）。因此这里显式物理删除。</p>
     *
     * @param packageId 套餐 ID
     * @return 删除行数
     */
    @Delete("DELETE FROM exam_package_item WHERE package_id = #{packageId}")
    int physicalDeleteByPackageId(@Param("packageId") Long packageId);
}
