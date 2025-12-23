package com.carrot.app.domain.category.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.carrot.app.domain.category.dto.CategoryResponse;
import com.carrot.app.domain.category.entity.Category;
import com.carrot.app.domain.category.repository.CategoryRepository;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @InjectMocks
    private CategoryService categoryService;

    @Mock
    private CategoryRepository categoryRepository;

    @Test
    @DisplayName("카테고리 전체 조회 - 계층 구조 확인")
    void getAllCategories_success() {
        // given
        // Root Category 1
        Category root1 = Category.builder()
                .id(1L)
                .name("Root 1")
                .displayOrder(1)
                .parent(null)
                .build();

        // Child Category 1-1
        Category child1_1 = Category.builder()
                .id(2L)
                .name("Child 1-1")
                .displayOrder(1)
                .parent(root1)
                .build();

        // Add child to root
        root1.setChildren(List.of(child1_1));

        // Root Category 2 (No children)
        Category root2 = Category.builder()
                .id(3L)
                .name("Root 2")
                .displayOrder(2)
                .parent(null)
                .children(new ArrayList<>())
                .build();

        List<Category> rootCategories = List.of(root1, root2);

        when(categoryRepository.findAllByParentIsNullOrderByDisplayOrderAsc()).thenReturn(rootCategories);

        // when
        List<CategoryResponse> responses = categoryService.getAllCategories();

        // then
        assertNotNull(responses);
        assertEquals(2, responses.size());

        // Check Root 1
        CategoryResponse response1 = responses.get(0);
        assertEquals(root1.getId(), response1.getId());
        assertEquals(root1.getName(), response1.getName());
        assertEquals(1, response1.getChildren().size());

        // Check Child 1-1
        CategoryResponse childResponse1 = response1.getChildren().get(0);
        assertEquals(child1_1.getId(), childResponse1.getId());
        assertEquals(child1_1.getName(), childResponse1.getName());

        // Check Root 2
        CategoryResponse response2 = responses.get(1);
        assertEquals(root2.getId(), response2.getId());
        assertTrue(response2.getChildren().isEmpty());

        verify(categoryRepository).findAllByParentIsNullOrderByDisplayOrderAsc();
    }
}
