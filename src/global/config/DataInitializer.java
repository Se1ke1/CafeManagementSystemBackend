package com.example.cafemanagementsystem.global.config;

import com.example.cafemanagementsystem.domains.menu.entity.Category;
import com.example.cafemanagementsystem.domains.menu.entity.Menu;
import com.example.cafemanagementsystem.domains.menu.entity.MenuStatus;
import com.example.cafemanagementsystem.domains.menu.entity.OptionGroup;
import com.example.cafemanagementsystem.domains.menu.repository.CategoryRepository;
import com.example.cafemanagementsystem.domains.menu.repository.MenuRepository;
import com.example.cafemanagementsystem.domains.users.entity.Role;
import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * SYS-01 데이터베이스 구축: 서버 시작 시 직원 계정과 기본 메뉴를 넣습니다.
 * 이미 데이터가 있으면 아무것도 하지 않습니다.
 */
@Component
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final MenuRepository menuRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${cafe.seed.manager-id}")
    private String managerId;
    @Value("${cafe.seed.manager-password}")
    private String managerPassword;
    @Value("${cafe.seed.staff-id}")
    private String staffId;
    @Value("${cafe.seed.staff-password}")
    private String staffPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seedStaff();
        seedMenus();
    }

    private void seedStaff() {
        if (!userRepository.existsById(managerId)) {
            userRepository.save(new User(managerId, passwordEncoder.encode(managerPassword), "점장", Role.MANAGER));
        }
        if (!userRepository.existsById(staffId)) {
            userRepository.save(new User(staffId, passwordEncoder.encode(staffPassword), "직원", Role.STAFF));
        }
    }

    private void seedMenus() {
        if (categoryRepository.count() > 0) {
            return;
        }
        Category coffee = categoryRepository.save(new Category("커피", 1));
        Category drink = categoryRepository.save(new Category("음료", 2));
        Category dessert = categoryRepository.save(new Category("디저트", 3));

        Menu americano = menuRepository.save(new Menu(coffee, "아메리카노", "진한 에스프레소와 물", 4500, 1));
        addTemperatureAndExtra(americano);

        Menu latte = menuRepository.save(new Menu(coffee, "카페라떼", "부드러운 우유와 에스프레소", 5000, 2));
        addTemperatureAndExtra(latte);

        Menu vanilla = menuRepository.save(new Menu(coffee, "바닐라라떼", "달콤한 바닐라 시럽 라떼", 5500, 3));
        addTemperatureAndExtra(vanilla);

        Menu lemonade = menuRepository.save(new Menu(drink, "레몬에이드", "상큼한 수제 레몬청 에이드", 5000, 4));
        OptionGroup lemonIce = lemonade.addOptionGroup("얼음", true, false, 1);
        lemonIce.addItem("얼음 적게", 0);
        lemonIce.addItem("얼음 보통", 0);

        Menu greenTea = menuRepository.save(new Menu(drink, "녹차라떼", "국내산 말차 라떼", 5500, 5));
        addTemperatureAndExtra(greenTea);

        menuRepository.save(new Menu(dessert, "치즈케이크", "진한 뉴욕 치즈케이크", 6000, 6));

        Menu croissant = menuRepository.save(new Menu(dessert, "크루아상", "버터 풍미 가득한 크루아상", 3500, 7));
        croissant.changeStatus(MenuStatus.SOLD_OUT);   // CUS-05 품절 표시 확인용 예시 데이터
    }

    private void addTemperatureAndExtra(Menu menu) {
        OptionGroup temp = menu.addOptionGroup("온도", true, false, 1);
        temp.addItem("ICE", 0);
        temp.addItem("HOT", 0);

        OptionGroup extra = menu.addOptionGroup("추가", false, true, 2);
        extra.addItem("샷 추가", 500);
        extra.addItem("시럽 추가", 0);
    }
}