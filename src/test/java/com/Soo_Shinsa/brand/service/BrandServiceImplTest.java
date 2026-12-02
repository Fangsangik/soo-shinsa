package com.Soo_Shinsa.brand.service;

import com.Soo_Shinsa.brand.dto.BrandUpdateRequestDto;
import com.Soo_Shinsa.brand.model.Brand;
import com.Soo_Shinsa.brand.repository.BrandRepository;
import com.Soo_Shinsa.category.dto.CategoryUpdateRequestDto;
import com.Soo_Shinsa.category.model.Category;
import com.Soo_Shinsa.category.repository.CategoryRepository;
import com.Soo_Shinsa.category.repository.SubCategoryRepository;
import com.Soo_Shinsa.category.service.CategoryServiceImpl;
import com.Soo_Shinsa.constant.BrandStatus;
import com.Soo_Shinsa.constant.Role;
import com.Soo_Shinsa.exception.NoAuthorizedException;
import com.Soo_Shinsa.user.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static com.Soo_Shinsa.support.Fixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 브랜드 수정은 소유 입점사·관리자만, 입점 승인 상태는 관리자만. 카테고리 수정은 관리자만. */
@ExtendWith(MockitoExtension.class)
class BrandServiceImplTest {
    @Mock BrandRepository brandRepository;
    @Mock SubCategoryRepository subCategoryRepository;
    @Mock CategoryRepository categoryRepository;
    @InjectMocks BrandServiceImpl service;
    @InjectMocks CategoryServiceImpl categoryService;

    User owner, otherVendor, admin, customer;
    Brand brand;

    @BeforeEach
    void setUp() {
        owner = user(1L, Role.VENDOR); otherVendor = user(2L, Role.VENDOR); admin = user(3L, Role.ADMIN); customer = user(4L, Role.CUSTOMER);
        brand = brand(100L, owner);
        ReflectionTestUtils.setField(brand, "status", BrandStatus.APPLY);
        lenient().when(brandRepository.findByIdOrElseThrow(100L)).thenReturn(brand);
    }

    @Test
    void 다른_입점사의_브랜드는_수정할_수_없다() {
        assertThatThrownBy(() -> service.update(otherVendor, new BrandUpdateRequestDto(null, "탈취", null, BrandStatus.OPEN), 100L))
                .isInstanceOf(NoAuthorizedException.class);
        assertThat(brand.getName()).isEqualTo("brand100");
    }

    @Test
    void 입점사는_자기_브랜드를_고칠_수_있지만_스스로_승인할_수는_없고_빈_필드는_유지된다() {
        service.update(owner, new BrandUpdateRequestDto(null, "새 이름", null, BrandStatus.OPEN), 100L);
        assertThat(brand.getName()).isEqualTo("새 이름");
        assertThat(brand.getContext()).isEqualTo("ctx");
        assertThat(brand.getStatus()).isEqualTo(BrandStatus.APPLY);

        service.update(admin, new BrandUpdateRequestDto(null, null, null, BrandStatus.OPEN), 100L);
        assertThat(brand.getStatus()).isEqualTo(BrandStatus.OPEN);
    }

    @Test
    void 카테고리_수정은_관리자만() {
        Category cat = withId(Category.builder().name("상의").build(), "id", 1L);
        lenient().when(categoryRepository.findByIdOrElseThrow(1L)).thenReturn(cat);
        CategoryUpdateRequestDto dto = new CategoryUpdateRequestDto();
        ReflectionTestUtils.setField(dto, "name", "하의");

        assertThatThrownBy(() -> categoryService.update(customer, dto, 1L)).isInstanceOf(NoAuthorizedException.class);
        assertThat(cat.getName()).isEqualTo("상의");
        assertThat(categoryService.update(admin, dto, 1L).getName()).isEqualTo("하의");
    }
}
