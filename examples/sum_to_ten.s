        .text
        .globl main
main:
        subu $sp, $sp, 16
        sw   $fp, 0($sp)
        sw   $ra, 4($sp)
        move $fp, $sp

        # i: int = 1;
        li   $t0, 1
        sw   $t0, 8($fp)

        # sum: int = 0;
        sw   $zero, 12($fp)

sum_to_ten_loop_test:
        lw   $t0, 8($fp)
        li   $t1, 10
        slt  $t2, $t1, $t0
        bne  $t2, $zero, sum_to_ten_loop_end

        lw   $t0, 12($fp)
        lw   $t1, 8($fp)
        addu $t0, $t0, $t1
        sw   $t0, 12($fp)

        lw   $t0, 8($fp)
        addiu $t0, $t0, 1
        sw   $t0, 8($fp)
        j    sum_to_ten_loop_test

sum_to_ten_loop_end:
        lw   $t0, 12($fp)
        subu $sp, $sp, 4
        sw   $t0, 0($sp)
        jal  output
        addu $sp, $sp, 4

        li   $v0, 0

        move $sp, $fp
        lw   $fp, 0($sp)
        lw   $ra, 4($sp)
        addu $sp, $sp, 16
        jr   $ra

        .globl output
output:
        subu $sp, $sp, 12
        sw   $fp, 0($sp)
        sw   $ra, 4($sp)
        sw   $a0, 8($sp)
        move $fp, $sp

        lw   $a0, 12($fp)
        li   $v0, 1
        syscall

        li   $a0, 10
        li   $v0, 11
        syscall

        li   $v0, 0

        lw   $a0, 8($fp)
        move $sp, $fp
        lw   $fp, 0($sp)
        lw   $ra, 4($sp)
        addu $sp, $sp, 12
        jr   $ra
