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

    // 提交前统一重排下标，避免删除行后出现下标空洞
    form.addEventListener('submit', reindex);
})();
