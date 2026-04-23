        .text
        .globl main
main:
        subu $sp, $sp, 16
        sw   $fp, 0($sp)
        sw   $ra, 4($sp)
        move $fp, $sp

        # x: int = input();
        jal  input
        sw   $v0, 8($fp)

        # y: int = input();
        jal  input
        sw   $v0, 12($fp)

        # output(x + y);
        lw   $t0, 8($fp)
        lw   $t1, 12($fp)
        addu $t0, $t0, $t1
        subu $sp, $sp, 4
        sw   $t0, 0($sp)
        jal  output
        addu $sp, $sp, 4

        # return 0;
        li   $v0, 0

        move $sp, $fp
        lw   $fp, 0($sp)
        lw   $ra, 4($sp)
        addu $sp, $sp, 16
        jr   $ra

        .globl input
input:
        subu $sp, $sp, 8
        sw   $fp, 0($sp)
        sw   $ra, 4($sp)
        move $fp, $sp

        li   $v0, 5
        syscall

        move $sp, $fp
        lw   $fp, 0($sp)
        lw   $ra, 4($sp)
        addu $sp, $sp, 8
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
