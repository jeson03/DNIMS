/* ============================================================
   入库/出库单明细行交互（原生 JavaScript，无外部依赖）
   - 添加/删除明细行并重新编号，保证 Spring 能按 details[0..n-1] 绑定
   - 出库表单选择商品后，从 option 的 data-stock / data-unit 显示当前库存提示
   服务端仍会重新校验全部数据，前端提示仅用于改善操作体验
   ============================================================ */
(function () {
    'use strict';

    var form = document.getElementById('orderForm');
    if (!form) {
        return;
    }
    var mode = form.getAttribute('data-mode');
    var rows = document.getElementById('detailRows');
    var template = document.getElementById('detailRowTemplate');
    var addBtn = document.getElementById('addRowBtn');
    if (!rows) {
        return;
    }

    /** 重新编号行号，并把所有表单字段的 details[i] 下标改为当前顺序 */
    function reindex() {
        var rowList = rows.querySelectorAll('.detail-row');
        Array.prototype.forEach.call(rowList, function (row, index) {
            var no = row.querySelector('.row-no');
            if (no) {
                no.textContent = String(index + 1);
            }
            Array.prototype.forEach.call(row.querySelectorAll('[name]'), function (el) {
                el.name = el.name.replace(/details\[\d+\]/, 'details[' + index + ']');
            });
        });
    }

    /** 出库表单：根据所选商品 option 的 data 属性显示当前库存提示 */
    function updateStockHint(row) {
        if (mode !== 'outbound') {
            return;
        }
        var select = row.querySelector('.product-select');
        var hint = row.querySelector('.stock-hint');
        if (!select || !hint) {
            return;
        }
        var option = select.options[select.selectedIndex];
        if (!option || !option.value) {
            hint.textContent = '选择商品后显示当前库存';
            hint.classList.add('empty');
            return;
        }
        hint.textContent = '当前库存：' + option.getAttribute('data-stock') + ' ' + option.getAttribute('data-unit');
        hint.classList.remove('empty');
    }

    function removeRow(row) {
        var rowList = rows.querySelectorAll('.detail-row');
        if (rowList.length <= 1) {
            // 至少保留一行：清空该行输入而不是删除
            Array.prototype.forEach.call(row.querySelectorAll('select'), function (select) {
                select.value = '';
            });
            Array.prototype.forEach.call(row.querySelectorAll('input'), function (input) {
                input.value = '';
            });
            updateStockHint(row);
            return;
        }
        row.remove();
        reindex();
    }

    function bindRow(row) {
        var select = row.querySelector('.product-select');
        if (select) {
            select.addEventListener('change', function () {
                updateStockHint(row);
            });
        }
        var removeBtn = row.querySelector('.js-remove-row');
        if (removeBtn) {
            removeBtn.addEventListener('click', function () {
                removeRow(row);
            });
        }
    }

    function addRow() {
        if (!template) {
            return;
        }
        var index = rows.querySelectorAll('.detail-row').length;
        var html = template.innerHTML.replace(/__INDEX__/g, String(index));
        rows.insertAdjacentHTML('beforeend', html);
        var newRow = rows.lastElementChild;
        bindRow(newRow);
        reindex();
        updateStockHint(newRow);
        var select = newRow.querySelector('.product-select');
        if (select) {
            select.focus();
        }
    }

    Array.prototype.forEach.call(rows.querySelectorAll('.detail-row'), function (row) {
        bindRow(row);
        updateStockHint(row);
    });

    if (addBtn) {
        addBtn.addEventListener('click', addRow);
    }

    // ------------------------------------------------------------
    // 新增自定义商品：AJAX 创建后立即加入所有商品下拉框并选中
    // ------------------------------------------------------------
    var quickCard = document.getElementById('quickProductCard');
    var openQuickBtn = document.getElementById('openQuickProductBtn');
    var cancelQuickBtn = document.getElementById('quickProductCancelBtn');
    var saveQuickBtn = document.getElementById('quickProductSaveBtn');
    var quickError = document.getElementById('quickProductError');
    var quickSuccess = document.getElementById('quickProductSuccess');

    function quickValue(id) {
        var el = document.getElementById(id);
        return el ? el.value.trim() : '';
    }

    function showQuickMessage(el, message) {
        if (!el) {
            return;
        }
        el.textContent = message;
        el.hidden = !message;
    }

    function productOptionLabel(p) {
        var spec = p.specification ? p.specification + '，' : '';
        return p.productCode + ' · ' + p.productName + '（' + spec + p.unit + '）';
    }

    function addProductOption(select, p) {
        if (!select) {
            return;
        }
        var opt = document.createElement('option');
        opt.value = String(p.productId);
        opt.textContent = productOptionLabel(p);
        opt.setAttribute('data-stock', p.stockText);
        opt.setAttribute('data-unit', p.unit);
        select.appendChild(opt);
    }

    function selectProductInRow(p) {
        var rowList = rows.querySelectorAll('.detail-row');
        var target = null;
        Array.prototype.forEach.call(rowList, function (row) {
            if (!target) {
                var sel = row.querySelector('.product-select');
                if (sel && !sel.value) {
                    target = row;
                }
            }
        });
        if (!target && rowList.length > 0) {
            target = rowList[rowList.length - 1];
        }
        if (!target) {
            return;
        }
        var select = target.querySelector('.product-select');
        if (select) {
            select.value = String(p.productId);
            updateStockHint(target);
        }
    }

    function quickCreateProduct() {
        if (!quickCard) {
            return;
        }
        showQuickMessage(quickError, '');
        showQuickMessage(quickSuccess, '');
        var productName = quickValue('quickProductName');
        var categoryId = quickValue('quickProductCategoryId');
        var unit = quickValue('quickProductUnit');
        if (!productName) {
            showQuickMessage(quickError, '请输入商品名称');
            return;
        }
        if (!categoryId) {
            showQuickMessage(quickError, '请选择商品分类');
            return;
        }
        if (!unit) {
            showQuickMessage(quickError, '请输入计量单位');
            return;
        }
        var params = new URLSearchParams();
        params.append('productCode', quickValue('quickProductCode'));
        params.append('productName', productName);
        params.append('categoryId', categoryId);
        params.append('unit', unit);
        params.append('unitPrice', quickValue('quickProductUnitPrice'));
        params.append('safetyStock', quickValue('quickProductSafetyStock'));
        params.append('specification', quickValue('quickProductSpecification'));
        if (saveQuickBtn) {
            saveQuickBtn.disabled = true;
        }
        fetch('/products/quick-create', {
            method: 'POST',
            headers: {'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8'},
            body: params.toString()
        }).then(function (resp) {
            return resp.json().then(function (json) {
                return {ok: resp.ok, data: json};
            });
        }).then(function (result) {
            if (!result.ok) {
                showQuickMessage(quickError, result.data.error || '新增商品失败，请检查输入');
                return;
            }
            var p = result.data;
            Array.prototype.forEach.call(document.querySelectorAll('.product-select'), function (sel) {
                // 跳过 <template> 内的 select（模板内容不在 document 选择器中）
                addProductOption(sel, p);
            });
            if (template) {
                var tplSelect = template.content
                    ? template.content.querySelector('.product-select')
                    : template.querySelector('.product-select');
                addProductOption(tplSelect, p);
            }
            selectProductInRow(p);
            ['quickProductName', 'quickProductCode', 'quickProductSpecification', 'quickProductUnit'].forEach(function (id) {
                var el = document.getElementById(id);
                if (el) {
                    el.value = '';
                }
            });
            var priceEl = document.getElementById('quickProductUnitPrice');
            if (priceEl) {
                priceEl.value = '0';
            }
            var safetyEl = document.getElementById('quickProductSafetyStock');
            if (safetyEl) {
                safetyEl.value = '0';
            }
            showQuickMessage(quickSuccess, '商品【' + p.productName + '（' + p.productCode + '）】已创建并选中，初始库存为 0，请继续填写数量。');
        }).catch(function () {
            showQuickMessage(quickError, '新增商品请求失败，请稍后重试');
        }).then(function () {
            if (saveQuickBtn) {
                saveQuickBtn.disabled = false;
            }
        });
    }

    if (quickCard && openQuickBtn) {
        openQuickBtn.addEventListener('click', function () {
            quickCard.hidden = false;
            showQuickMessage(quickError, '');
            showQuickMessage(quickSuccess, '');
            quickCard.scrollIntoView({behavior: 'smooth', block: 'start'});
            var nameEl = document.getElementById('quickProductName');
            if (nameEl) {
                nameEl.focus();
            }
        });
    }
    if (quickCard && cancelQuickBtn) {
        cancelQuickBtn.addEventListener('click', function () {
            quickCard.hidden = true;
        });
    }
    if (quickCard && saveQuickBtn) {
        saveQuickBtn.addEventListener('click', quickCreateProduct);
    }

    // 提交前统一重排下标，避免删除行后出现下标空洞
    form.addEventListener('submit', reindex);
})();
