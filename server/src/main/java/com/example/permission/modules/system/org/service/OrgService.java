package com.example.permission.modules.system.org.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageQuery;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.system.org.dto.DeptDTO;
import com.example.permission.modules.system.org.dto.PostDTO;
import com.example.permission.modules.system.org.dto.UserOrgDTO;
import com.example.permission.modules.system.org.entity.SysDept;
import com.example.permission.modules.system.org.entity.SysPost;
import com.example.permission.modules.system.org.mapper.DeptMapper;
import com.example.permission.modules.system.org.mapper.PostMapper;
import com.example.permission.modules.system.org.vo.DeptTreeVO;
import com.example.permission.modules.system.org.vo.UserOrgVO;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class OrgService {

    private final DeptMapper deptMapper;
    private final PostMapper postMapper;
    private final UserMapper userMapper;

    public List<DeptTreeVO> deptTree() {
        List<SysDept> depts = deptMapper.selectList(new LambdaQueryWrapper<SysDept>()
                .orderByAsc(SysDept::getSort).orderByAsc(SysDept::getId));
        Map<Long, DeptTreeVO> map = new LinkedHashMap<Long, DeptTreeVO>();
        for (SysDept dept : depts) {
            map.put(dept.getId(), toTree(dept));
        }
        List<DeptTreeVO> roots = new ArrayList<DeptTreeVO>();
        for (DeptTreeVO node : map.values()) {
            if (node.getParentId() == null || node.getParentId() == 0L || !map.containsKey(node.getParentId())) {
                roots.add(node);
            } else {
                map.get(node.getParentId()).getChildren().add(node);
            }
        }
        return roots;
    }

    public SysDept deptDetail(Long id) {
        SysDept dept = deptMapper.selectById(id);
        if (dept == null) {
            throw new ServiceException("部门不存在");
        }
        return dept;
    }

    public List<Long> leaderIds(Long deptId) {
        List<Long> ids = deptMapper.selectLeaderIds(deptId);
        return ids == null ? new ArrayList<Long>() : ids;
    }

    public List<SysUser> members(Long deptId) {
        deptDetail(deptId);
        List<SysUser> users = deptMapper.selectMembers(deptId);
        return users == null ? new ArrayList<SysUser>() : users;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long addDept(DeptDTO dto) {
        checkDeptCode(dto.getDeptCode(), null);
        Long parentId = dto.getParentId() == null ? 0L : dto.getParentId();
        if (parentId != 0L) {
            deptDetail(parentId);
        }
        SysDept dept = new SysDept();
        fillDept(dept, dto, parentId);
        deptMapper.insert(dept);
        saveLeaders(dept.getId(), dto.getLeaderIds());
        return dept.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateDept(Long id, DeptDTO dto) {
        SysDept dept = deptDetail(id);
        checkDeptCode(dto.getDeptCode(), id);
        Long parentId = dto.getParentId() == null ? 0L : dto.getParentId();
        if (id.equals(parentId)) {
            throw new ServiceException("上级部门不能是自己");
        }
        if (parentId != 0L) {
            deptDetail(parentId);
            if (isDescendant(parentId, id)) {
                throw new ServiceException("不能把部门移动到自己的下级");
            }
        }
        fillDept(dept, dto, parentId);
        deptMapper.updateById(dept);
        saveLeaders(id, dto.getLeaderIds());
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteDept(Long id) {
        deptDetail(id);
        if (deptMapper.countChildren(id) > 0) {
            throw new ServiceException("请先删除下级部门");
        }
        if (deptMapper.countMembers(id) > 0) {
            throw new ServiceException("部门下仍有成员，不能删除");
        }
        deptMapper.deleteLeaders(id);
        deptMapper.deleteById(id);
    }

    public PageResult<SysPost> postPage(PageQuery query, String keyword, Integer status) {
        LambdaQueryWrapper<SysPost> wrapper = new LambdaQueryWrapper<SysPost>();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(SysPost::getPostName, keyword.trim()).or().like(SysPost::getPostCode, keyword.trim()));
        }
        if (status != null) {
            wrapper.eq(SysPost::getStatus, status);
        }
        wrapper.orderByAsc(SysPost::getSort).orderByAsc(SysPost::getId);
        return PageResult.of(postMapper.selectPage(new Page<SysPost>(query.getPageNum(), query.getPageSize()), wrapper));
    }

    public List<SysPost> postOptions() {
        return postMapper.selectList(new LambdaQueryWrapper<SysPost>()
                .eq(SysPost::getStatus, Constants.STATUS_NORMAL)
                .orderByAsc(SysPost::getSort));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long addPost(PostDTO dto) {
        checkPostCode(dto.getPostCode(), null);
        SysPost post = new SysPost();
        fillPost(post, dto);
        postMapper.insert(post);
        return post.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updatePost(Long id, PostDTO dto) {
        SysPost post = requirePost(id);
        checkPostCode(dto.getPostCode(), id);
        fillPost(post, dto);
        postMapper.updateById(post);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deletePost(Long id) {
        requirePost(id);
        if (postMapper.countUsers(id) > 0) {
            throw new ServiceException("岗位仍有任职人员，不能删除");
        }
        postMapper.deleteById(id);
    }

    public UserOrgVO userOrg(Long userId) {
        UserOrgVO vo = new UserOrgVO();
        vo.setUserId(userId);
        Long primary = deptMapper.selectPrimaryDeptId(userId);
        vo.setDeptId(primary);
        if (primary != null) {
            SysDept dept = deptMapper.selectById(primary);
            vo.setDeptName(dept == null ? null : dept.getDeptName());
            fillPath(vo, primary);
        }
        List<Long> deptIds = deptMapper.selectDeptIdsByUserId(userId);
        if (deptIds != null) {
            for (Long deptId : deptIds) {
                if (primary == null || !primary.equals(deptId)) {
                    vo.getExtraDeptIds().add(deptId);
                }
            }
        }
        List<Long> postIds = deptMapper.selectPostIdsByUserId(userId);
        if (postIds != null) {
            vo.setPostIds(postIds);
        }
        return vo;
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveUserOrg(Long userId, UserOrgDTO dto) {
        if (dto == null) {
            return;
        }
        deptMapper.deleteUserDepts(userId);
        deptMapper.deleteUserPosts(userId);
        if (dto.getDeptId() != null) {
            requireEnabledDept(dto.getDeptId());
            deptMapper.insertUserDept(userId, dto.getDeptId(), 1);
        }
        if (dto.getExtraDeptIds() != null) {
            Set<Long> seen = new HashSet<Long>();
            if (dto.getDeptId() != null) {
                seen.add(dto.getDeptId());
            }
            for (Long deptId : dto.getExtraDeptIds()) {
                if (deptId == null || !seen.add(deptId)) {
                    continue;
                }
                requireEnabledDept(deptId);
                deptMapper.insertUserDept(userId, deptId, 0);
            }
        }
        if (dto.getPostIds() != null && dto.getDeptId() != null) {
            Set<Long> seen = new HashSet<Long>();
            for (Long postId : dto.getPostIds()) {
                if (postId == null || !seen.add(postId)) {
                    continue;
                }
                requirePost(postId);
                deptMapper.insertUserPost(userId, dto.getDeptId(), postId);
            }
        }
    }

    public List<SysDept> enabledDepts() {
        return deptMapper.selectList(new LambdaQueryWrapper<SysDept>()
                .eq(SysDept::getStatus, Constants.STATUS_NORMAL)
                .orderByAsc(SysDept::getSort));
    }

    public SysDept requireEnabledDept(Long id) {
        SysDept dept = deptDetail(id);
        if (!Constants.STATUS_NORMAL.equals(dept.getStatus())) {
            throw new ServiceException("部门已停用");
        }
        return dept;
    }

    public Long parentDeptId(Long deptId) {
        SysDept dept = deptMapper.selectById(deptId);
        if (dept == null || dept.getParentId() == null || dept.getParentId() == 0L) {
            return null;
        }
        return dept.getParentId();
    }

    public Long ancestorDeptId(Long deptId, int level) {
        Long current = deptId;
        for (int i = 0; i < level && current != null; i++) {
            current = parentDeptId(current);
        }
        return current;
    }

    private void fillPath(UserOrgVO vo, Long deptId) {
        List<String> ids = new ArrayList<String>();
        List<String> names = new ArrayList<String>();
        Long current = deptId;
        int guard = 0;
        while (current != null && current != 0L && guard++ < 20) {
            SysDept dept = deptMapper.selectById(current);
            if (dept == null) {
                break;
            }
            ids.add(0, String.valueOf(dept.getId()));
            names.add(0, dept.getDeptName());
            current = dept.getParentId();
        }
        vo.setDeptPathIds(ids);
        vo.setDeptPathNames(names);
    }

    private DeptTreeVO toTree(SysDept dept) {
        DeptTreeVO vo = new DeptTreeVO();
        vo.setId(dept.getId());
        vo.setParentId(dept.getParentId());
        vo.setDeptName(dept.getDeptName());
        vo.setDeptCode(dept.getDeptCode());
        vo.setSort(dept.getSort());
        vo.setStatus(dept.getStatus());
        vo.setRemark(dept.getRemark());
        List<Long> leaders = deptMapper.selectLeaderIds(dept.getId());
        if (leaders != null) {
            vo.setLeaderIds(leaders);
            for (Long userId : leaders) {
                SysUser user = userMapper.selectById(userId);
                if (user != null) {
                    vo.getLeaderNames().add(StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername());
                }
            }
        }
        return vo;
    }

    private void fillDept(SysDept dept, DeptDTO dto, Long parentId) {
        dept.setParentId(parentId);
        dept.setDeptName(dto.getDeptName().trim());
        dept.setDeptCode(dto.getDeptCode().trim());
        dept.setSort(dto.getSort() == null ? 0 : dto.getSort());
        dept.setStatus(dto.getStatus() == null ? Constants.STATUS_NORMAL : dto.getStatus());
        dept.setRemark(dto.getRemark() == null ? "" : dto.getRemark());
    }

    private void fillPost(SysPost post, PostDTO dto) {
        post.setPostName(dto.getPostName().trim());
        post.setPostCode(dto.getPostCode().trim());
        post.setSort(dto.getSort() == null ? 0 : dto.getSort());
        post.setStatus(dto.getStatus() == null ? Constants.STATUS_NORMAL : dto.getStatus());
        post.setRemark(dto.getRemark() == null ? "" : dto.getRemark());
    }

    private void saveLeaders(Long deptId, List<Long> leaderIds) {
        deptMapper.deleteLeaders(deptId);
        if (leaderIds == null) {
            return;
        }
        int sort = 1;
        Set<Long> seen = new HashSet<Long>();
        for (Long userId : leaderIds) {
            if (userId == null || !seen.add(userId)) {
                continue;
            }
            SysUser user = userMapper.selectById(userId);
            if (user == null || !Constants.STATUS_NORMAL.equals(user.getStatus())) {
                throw new ServiceException("负责人必须是启用中的用户");
            }
            deptMapper.insertLeader(deptId, userId, sort++);
        }
    }

    private boolean isDescendant(Long maybeChild, Long ancestor) {
        Long current = maybeChild;
        int guard = 0;
        while (current != null && current != 0L && guard++ < 30) {
            if (ancestor.equals(current)) {
                return true;
            }
            SysDept dept = deptMapper.selectById(current);
            current = dept == null ? null : dept.getParentId();
        }
        return false;
    }

    private void checkDeptCode(String code, Long excludeId) {
        LambdaQueryWrapper<SysDept> wrapper = new LambdaQueryWrapper<SysDept>().eq(SysDept::getDeptCode, code.trim());
        if (excludeId != null) {
            wrapper.ne(SysDept::getId, excludeId);
        }
        Long count = deptMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new ServiceException("部门编码已存在");
        }
    }

    private void checkPostCode(String code, Long excludeId) {
        LambdaQueryWrapper<SysPost> wrapper = new LambdaQueryWrapper<SysPost>().eq(SysPost::getPostCode, code.trim());
        if (excludeId != null) {
            wrapper.ne(SysPost::getId, excludeId);
        }
        Long count = postMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new ServiceException("岗位编码已存在");
        }
    }

    private SysPost requirePost(Long id) {
        SysPost post = postMapper.selectById(id);
        if (post == null) {
            throw new ServiceException("岗位不存在");
        }
        return post;
    }
}
