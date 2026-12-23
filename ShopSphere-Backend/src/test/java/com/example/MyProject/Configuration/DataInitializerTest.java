package com.example.MyProject.Configuration;

import com.example.MyProject.Models.Category;
import com.example.MyProject.Models.Coupon;
import com.example.MyProject.Repository.CategoryRepository;
import com.example.MyProject.Repository.CouponRepository;
import com.example.MyProject.Repository.ProductRepository;
import com.example.MyProject.Repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DataInitializerTest {

    @Mock private UserRepository userRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private ProductRepository productRepository;
    @Mock private CouponRepository couponRepository;
    @Mock private PasswordEncoder passwordEncoder;

    @Test
    void doesNotCreateAdminWithoutConfiguredPassword_andIsIdempotentOnSecondRun() {
        DataInitializer initializer = new DataInitializer(
                userRepository, categoryRepository, productRepository, couponRepository, passwordEncoder);
        ReflectionTestUtils.setField(initializer, "adminEmail", "admin@shopsphere.com");
        ReflectionTestUtils.setField(initializer, "adminUsername", "admin");
        ReflectionTestUtils.setField(initializer, "adminPassword", "");

        when(categoryRepository.findByNameIgnoreCase(anyString()))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(Category.builder().categoryId(1L).name("Existing").build()));
        when(categoryRepository.save(any(Category.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productRepository.count()).thenReturn(0L, 4L);
        when(couponRepository.existsByCodeIgnoreCase(anyString())).thenReturn(false, false, false, true, true, true);

        initializer.run();
        initializer.run();

        verify(userRepository, never()).save(any());
        verify(productRepository, times(1)).saveAll(anyList());
        verify(couponRepository, times(1)).saveAll(anyList());
    }
}
