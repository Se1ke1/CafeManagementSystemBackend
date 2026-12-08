package com.example.cafemanagementsystem.domains.menu.repository;

import com.example.cafemanagementsystem.domains.menu.entity.MenuOption;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MenuOptionRepository extends JpaRepository<MenuOption, UUID> {
    @Query("""
            select g from MenuOption g left join fetch g.optionItems
            where g.menuItem.id in :menuIds and g.state = true order by g.id
            """)
    List<MenuOption> findCartGroups(@Param("menuIds") Collection<UUID> menuIds);
}
