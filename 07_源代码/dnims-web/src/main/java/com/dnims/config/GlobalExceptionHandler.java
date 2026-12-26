package com.dnims.config;

import com.dnims.common.ForbiddenException;
import com.dnims.common.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理：把各类异常统一渲染为 error.html 错误页。
 * Controller 内可预期的业务校验错误会由各 Controller 自行捕获并回显到表单/列表页，
 * 未被捕获的权限、资源不存在、参数类型等错误由本类处理。
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ForbiddenException.class)
    public ModelAndView handleForbidden(ForbiddenException e) {
        return errorView(HttpStatus.FORBIDDEN, "无访问权限", e.getMessage());
    }

    @ExceptionHandler(NotFoundException.class)
    public ModelAndView handleNotFound(NotFoundException e) {
        return errorView(HttpStatus.NOT_FOUND, "资源不存在", e.getMessage());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ModelAndView handleNoResource(NoResourceFoundException e) {
        return errorView(HttpStatus.NOT_FOUND, "页面不存在", "您访问的页面不存在或已被移除。");
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
            BindException.class, MethodArgumentNotValidException.class})
    public ModelAndView handleBadRequest(Exception e) {
        return errorView(HttpStatus.BAD_REQUEST, "请求参数有误", "请求参数格式不正确，请返回上一页检查后重试。");
    }

    @ExceptionHandler(Exception.class)
    public ModelAndView handleServerError(Exception e) {
        log.error("系统未处理异常", e);
        return errorView(HttpStatus.INTERNAL_SERVER_ERROR, "系统内部错误", "系统处理请求时发生错误，请稍后重试或联系管理员。");
    }

    private ModelAndView errorView(HttpStatus status, String title, String message) {
        ModelAndView mav = new ModelAndView("error");
        mav.setStatus(status);
        mav.addObject("status", status.value());
        mav.addObject("title", title);
        mav.addObject("message", message);
        return mav;
    }
}
